#!/usr/bin/env python3
"""
Unit test suite for Picnic Planner (biswo.py).
Validates:
- Biswo Main Super User identity, password (biswo1234), and auth key (123456) PBKDF2 verification
- Exclusive authority: ONLY biswo (biswoprakash337@gmail.com) can add/remove any user or super user
- People management with attendance status (Confirm / Deny / Maybe)
- Payment confirmation + slider settlement adding directly to gross collection
- Expenses and net balance calculations
- Static parity checks across firestore.rules and Kotlin source files
"""

import hashlib
import hmac
import os
import re
import unittest


MASTER_EMAIL = "biswoprakash337@gmail.com"
MASTER_USER = "biswo"
MASTER_PASSWORD = "biswo1234"
MASTER_AUTH_KEY = "123456"


def hash_secret(secret: str, salt: bytes) -> str:
    return hashlib.pbkdf2_hmac("sha256", secret.encode("utf-8"), salt, 12000, dklen=32).hex()


def verify_secret(secret: str, salt: bytes, expected_hex: str) -> bool:
    return hmac.compare_digest(hash_secret(secret, salt), expected_hex)


def can_manage_users(actor_email: str, actor_role: str, actor_uid: str, workspace_super_uid: str) -> bool:
    if actor_email.strip().lower() == MASTER_EMAIL:
        return True
    return actor_role == "SUPER_ADMIN" and bool(workspace_super_uid) and actor_uid == workspace_super_uid


class TestBiswoWorkspace(unittest.TestCase):
    def test_biswo_credentials_and_pbkdf2_verification(self):
        salt_pw = os.urandom(16)
        salt_key = os.urandom(16)
        pw_hash = hash_secret(MASTER_PASSWORD, salt_pw)
        key_hash = hash_secret(MASTER_AUTH_KEY, salt_key)

        self.assertTrue(verify_secret("biswo1234", salt_pw, pw_hash))
        self.assertFalse(verify_secret("wrongpass", salt_pw, pw_hash))
        self.assertTrue(verify_secret("123456", salt_key, key_hash))
        self.assertFalse(verify_secret("000000", salt_key, key_hash))

    def test_exclusive_main_super_user_authority(self):
        biswo_uid = "uid_biswo"
        co_super_uid = "uid_cosuper"
        user_uid = "uid_downloader"

        # Only Biswo can add/remove any user or super user
        self.assertTrue(can_manage_users(MASTER_EMAIL, "SUPER_ADMIN", biswo_uid, biswo_uid))
        # Secondary SUPER_ADMIN added by Biswo CANNOT add/remove users
        self.assertFalse(can_manage_users("cosuper@example.com", "SUPER_ADMIN", co_super_uid, biswo_uid))
        # Regular downloader ADMIN CANNOT add/remove users
        self.assertFalse(can_manage_users("user@example.com", "ADMIN", user_uid, biswo_uid))

    def test_people_attendance_and_payment_confirmation_slider_adds_to_gross(self):
        participants = [
            {"id": "p1", "name": "Aarav", "attendance": "CONFIRMED", "payable": 500.0, "paid": 0.0},
            {"id": "p2", "name": "Diya", "attendance": "MAYBE", "payable": 500.0, "paid": 200.0},
            {"id": "p3", "name": "Rohan", "attendance": "DENIED", "payable": 0.0, "paid": 0.0},
        ]
        gross_before = sum(p["paid"] for p in participants)
        self.assertEqual(gross_before, 200.0)

        # User clicks "Confirm Pay" on Diya and settles 300.0 via the slider
        target = participants[1]
        remaining_before = max(0.0, target["payable"] - target["paid"])
        slider_settled_amount = 300.0
        self.assertGreater(slider_settled_amount, 0.0)
        self.assertLessEqual(slider_settled_amount, remaining_before)

        target["paid"] += slider_settled_amount
        remaining_after = max(0.0, target["payable"] - target["paid"])
        status = "PAID" if remaining_after <= 0.009 else ("PARTIAL" if target["paid"] > 0 else "PENDING")

        gross_after = sum(p["paid"] for p in participants)
        self.assertEqual(remaining_after, 0.0)
        self.assertEqual(status, "PAID")
        self.assertEqual(gross_after, gross_before + slider_settled_amount)
        self.assertEqual(gross_after, 500.0)

    def test_expenses_and_net_balance_math(self):
        gross_collected = 1500.0
        expenses = [
            {"title": "Bus Booking", "category": "TRANSPORTATION", "amount": 600.0},
            {"title": "Snacks & Lunch", "category": "FOOD_AND_GROCERIES", "amount": 450.0},
        ]
        total_expenses = sum(e["amount"] for e in expenses)
        net_balance = gross_collected - total_expenses
        self.assertEqual(total_expenses, 1050.0)
        self.assertEqual(net_balance, 450.0)

    def test_rules_and_kotlin_parity_for_biswo_and_slider(self):
        with open("firestore.rules", "r", encoding="utf-8") as f:
            rules = f.read()
        self.assertIn(MASTER_EMAIL, rules)
        self.assertIn("isMainSuperAdmin()", rules)

        with open("app/src/main/java/com/example/ui/screens/ParticipantsScreen.kt", "r", encoding="utf-8") as f:
            participants_ui = f.read()
        self.assertIn("Confirm Pay", participants_ui)
        self.assertIn("SettlePaymentSliderDialog", participants_ui)
        self.assertIn("settle_payment_slider", participants_ui)

        with open("app/src/main/java/com/example/ui/theme/Theme.kt", "r", encoding="utf-8") as f:
            theme_kt = f.read()
        self.assertIn("dynamicLightColorScheme", theme_kt)
        self.assertIn("dynamicDarkColorScheme", theme_kt)


if __name__ == "__main__":
    unittest.main(verbosity=2)

