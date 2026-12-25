package com.example.data.remote

import com.example.data.model.AdminSession
import com.example.data.model.ExpenseCategory
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentStatus
import com.example.data.model.PicnicStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

object SampleDataSeeder {

    suspend fun seedDevelopmentData(
        db: FirebaseFirestore,
        admin: AdminSession
    ): Result<Unit> {
        val uid = Firebase.auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Must be signed in."))
        return try {
            val batch = db.batch()
            val plan1Id = "sample_plan_emerald_lake"
            val plan2Id = "sample_plan_pine_ridge"

            batch.set(
                db.collection("picnic_plans").document(plan1Id),
                mapOf(
                    "name" to "Emerald Lake Summer Retreat",
                    "destination" to "Emerald Lake Botanical Park",
                    "picnicDate" to "2026-12-28",
                    "startTime" to "07:30 AM",
                    "returnTime" to "06:30 PM",
                    "startingLocation" to "Meadow Club Central Gate",
                    "transportationDetails" to "28-seater AC Coach (Greenline Travels)",
                    "estimatedBudget" to 5000.0,
                    "perPersonContribution" to 500.0,
                    "foodMenu" to "Herb grilled sandwiches, fresh berry bowls, pasta salad, iced mint lemonade",
                    "activities" to "Paddle boating, nature photography walk, acoustic bonfire, lawn relay",
                    "specialInstructions" to "Carry reusable water bottles, sun hats, and light jackets for evening breeze.",
                    "description" to "Full-day lakeside community picnic with outdoor games and catered lunch.",
                    "status" to PicnicStatus.UPCOMING.name,
                    "archived" to false,
                    "createdByUid" to uid,
                    "createdByUsername" to admin.username,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            batch.set(
                db.collection("picnic_plans").document(plan2Id),
                mapOf(
                    "name" to "Pine Ridge Autumn Harvest",
                    "destination" to "Pine Ridge Orchard & Lookout",
                    "picnicDate" to "2026-11-14",
                    "startTime" to "08:00 AM",
                    "returnTime" to "05:30 PM",
                    "startingLocation" to "North Valley Plaza",
                    "transportationDetails" to "Carpool convoy (4 SUVs)",
                    "estimatedBudget" to 3000.0,
                    "perPersonContribution" to 500.0,
                    "foodMenu" to "Wood-fired flatbreads, roasted squash soup, apple cider, honey cakes",
                    "activities" to "Orchard picking, ridge hike, sunset tea circle",
                    "specialInstructions" to "Wear trail shoes for the orchard ridge path.",
                    "description" to "Completed harvest picnic with full financial settlement.",
                    "status" to PicnicStatus.COMPLETED.name,
                    "archived" to false,
                    "createdByUid" to uid,
                    "createdByUsername" to admin.username,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )

            data class SeedPerson(val id: String, val name: String, val phone: String, val address: String, val notes: String)
            val people = listOf(
                SeedPerson("sample_p_1", "Clara Bennett", "555-0142", "14 Oak Lane", "Vegetarian meal preference"),
                SeedPerson("sample_p_2", "Marcus Vance", "555-0188", "29 Maple Court", "Bringing acoustic guitar"),
                SeedPerson("sample_p_3", "Priya Nair", "555-0164", "88 Cedar Ave", "First-aid kit volunteer"),
                SeedPerson("sample_p_4", "Daniel Brooks", "555-0191", "7 Birchwood Dr", "Photography coordinator"),
                SeedPerson("sample_p_5", "Elena Rostova", "555-0129", "41 Willow St", "Gluten-free snack request")
            )

            people.forEach { p ->
                batch.set(
                    db.collection("participants").document(p.id),
                    mapOf(
                        "fullName" to p.name,
                        "phone" to p.phone,
                        "address" to p.address,
                        "registrationDate" to "2026-12-05",
                        "notes" to p.notes,
                        "archived" to false,
                        "createdByUid" to uid,
                        "createdByUsername" to admin.username,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            data class SeedReg(
                val id: String,
                val planId: String,
                val planName: String,
                val person: SeedPerson,
                val payable: Double,
                val paid: Double,
                val status: PaymentStatus
            )
            val regs = listOf(
                SeedReg("sample_reg_1", plan1Id, "Emerald Lake Summer Retreat", people[0], 500.0, 500.0, PaymentStatus.PAID),
                SeedReg("sample_reg_2", plan1Id, "Emerald Lake Summer Retreat", people[1], 500.0, 350.0, PaymentStatus.PARTIAL),
                SeedReg("sample_reg_3", plan1Id, "Emerald Lake Summer Retreat", people[2], 500.0, 750.0, PaymentStatus.PAID),
                SeedReg("sample_reg_4", plan1Id, "Emerald Lake Summer Retreat", people[3], 500.0, 0.0, PaymentStatus.PENDING),
                SeedReg("sample_reg_5", plan1Id, "Emerald Lake Summer Retreat", people[4], 500.0, 300.0, PaymentStatus.PARTIAL),
                SeedReg("sample_reg_6", plan2Id, "Pine Ridge Autumn Harvest", people[0], 500.0, 500.0, PaymentStatus.PAID),
                SeedReg("sample_reg_7", plan2Id, "Pine Ridge Autumn Harvest", people[1], 500.0, 500.0, PaymentStatus.PAID)
            )

            regs.forEach { r ->
                batch.set(
                    db.collection("picnic_participants").document(r.id),
                    mapOf(
                        "picnicPlanId" to r.planId,
                        "picnicPlanName" to r.planName,
                        "participantId" to r.person.id,
                        "participantName" to r.person.name,
                        "registrationDate" to "2026-12-06",
                        "amountPayable" to r.payable,
                        "amountPaid" to r.paid,
                        "remainingBalance" to (r.payable - r.paid).coerceAtLeast(0.0),
                        "paymentStatus" to r.status.name,
                        "notes" to r.person.notes,
                        "active" to true,
                        "createdByUid" to uid,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            data class SeedPay(val id: String, val code: String, val reg: SeedReg, val amt: Double, val date: String, val method: PaymentMethod, val ref: String)
            val payments = listOf(
                SeedPay("sample_pay_1", "TXN-20261206-A101", regs[0], 500.0, "2026-12-06", PaymentMethod.UPI, "UPI-882341"),
                SeedPay("sample_pay_2", "TXN-20261207-B204", regs[1], 350.0, "2026-12-07", PaymentMethod.CASH, ""),
                SeedPay("sample_pay_3", "TXN-20261208-C309", regs[2], 750.0, "2026-12-08", PaymentMethod.BANK_TRANSFER, "NEFT-44210"),
                SeedPay("sample_pay_4", "TXN-20261210-D412", regs[4], 300.0, "2026-12-10", PaymentMethod.UPI, "UPI-774102"),
                SeedPay("sample_pay_5", "TXN-20261110-E515", regs[5], 500.0, "2026-11-10", PaymentMethod.CASH, ""),
                SeedPay("sample_pay_6", "TXN-20261111-F618", regs[6], 500.0, "2026-11-11", PaymentMethod.UPI, "UPI-331094")
            )

            payments.forEach { p ->
                batch.set(
                    db.collection("payments").document(p.id),
                    mapOf(
                        "transactionCode" to p.code,
                        "picnicPlanId" to p.reg.planId,
                        "picnicPlanName" to p.reg.planName,
                        "participantId" to p.reg.person.id,
                        "participantName" to p.reg.person.name,
                        "registrationId" to p.reg.id,
                        "amount" to p.amt,
                        "paymentDate" to p.date,
                        "method" to p.method.name,
                        "reference" to p.ref,
                        "description" to if (p.amt > p.reg.payable) "Picnic contribution + extra support" else "Picnic contribution payment",
                        "overpaymentAuthorized" to (p.amt > p.reg.payable),
                        "recordedByUid" to uid,
                        "recordedByUsername" to admin.username,
                        "voided" to false,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            data class SeedExp(val id: String, val title: String, val cat: ExpenseCategory, val amt: Double, val date: String, val paidTo: String, val planId: String, val planName: String)
            val expenses = listOf(
                SeedExp("sample_exp_1", "Charter Coach Deposit", ExpenseCategory.TRANSPORTATION, 120.0, "2026-12-09", "Greenline Travels", plan1Id, "Emerald Lake Summer Retreat"),
                SeedExp("sample_exp_2", "Fresh Produce & Lunch Catering", ExpenseCategory.FOOD_AND_GROCERIES, 85.0, "2026-12-12", "Meadow Grocers", plan1Id, "Emerald Lake Summer Retreat"),
                SeedExp("sample_exp_3", "Botanical Park Entry Passes", ExpenseCategory.TICKETS_AND_FEES, 35.0, "2026-12-13", "Park Ticket Office", plan1Id, "Emerald Lake Summer Retreat"),
                SeedExp("sample_exp_4", "Bunting & Picnic Table Linens", ExpenseCategory.DECORATIONS, 22.0, "2026-12-13", "Craft Barn", plan1Id, "Emerald Lake Summer Retreat"),
                SeedExp("sample_exp_5", "Orchard Tasting & Cider", ExpenseCategory.FOOD_AND_GROCERIES, 65.0, "2026-11-14", "Pine Ridge Farm", plan2Id, "Pine Ridge Autumn Harvest")
            )

            expenses.forEach { e ->
                batch.set(
                    db.collection("expenses").document(e.id),
                    mapOf(
                        "title" to e.title,
                        "category" to e.cat.name,
                        "amount" to e.amt,
                        "expenseDate" to e.date,
                        "paidTo" to e.paidTo,
                        "description" to "Sample development expense record",
                        "picnicPlanId" to e.planId,
                        "picnicPlanName" to e.planName,
                        "addedByUid" to uid,
                        "addedByUsername" to admin.username,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                mapOf(
                    "adminUid" to uid,
                    "adminUsername" to admin.username,
                    "actionType" to "SAMPLE_DATA_SEEDED",
                    "entityType" to "SETTINGS",
                    "entityId" to "seed",
                    "summary" to "Loaded sample picnic plans, participants, payments, and expenses",
                    "details" to "2 plans, 5 participants, 7 registrations, 6 payments, 5 expenses",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "seed")
            Result.failure(e)
        }
    }
}
