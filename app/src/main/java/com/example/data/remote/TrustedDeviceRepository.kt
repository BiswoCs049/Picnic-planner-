package com.example.data.remote

import android.content.Context
import androidx.annotation.Keep
import com.example.data.security.TrustedDeviceStore
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.UUID

@Keep
@IgnoreExtraProperties
data class TrustedDeviceRecord(
    @DocumentId val id: String = "",
    val deviceTokenHash: String = "",
    val deviceLabel: String = "",
    val ownerUid: String = "",
    val ownerEmail: String = "",
    @ServerTimestamp val boundAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface TrustedDeviceStatus {
    data object NoneRegistered : TrustedDeviceStatus
    data class ThisDeviceTrusted(val record: TrustedDeviceRecord) : TrustedDeviceStatus
    data class OtherDeviceTrusted(val record: TrustedDeviceRecord) : TrustedDeviceStatus
}

/**
 * Manages the single owner-trusted device bound to `/settings/trusted_device` in Firestore.
 * Only a lowercase SHA-256 digest of the device's Keystore-sealed secret is stored remotely;
 * no plaintext device token is ever transmitted or persisted outside the device.
 */
class TrustedDeviceRepository(
    private val db: FirebaseFirestore,
    private val deviceStore: TrustedDeviceStore,
    private val auth: FirebaseAuth? = null
) {
    companion object {
        const val COLLECTION_SETTINGS = "settings"
        const val DOC_TRUSTED_DEVICE = "trusted_device"

        fun evaluateStatus(
            record: TrustedDeviceRecord?,
            ownerEmail: String,
            deviceStore: TrustedDeviceStore
        ): TrustedDeviceStatus {
            if (record == null || record.deviceTokenHash.isBlank()) {
                return TrustedDeviceStatus.NoneRegistered
            }
            val cleanOwnerEmail = ownerEmail.trim().lowercase()
            val emailMatches = record.ownerEmail.isBlank() ||
                record.ownerEmail.trim().equals(cleanOwnerEmail, ignoreCase = true)
            return if (emailMatches && deviceStore.matchesServerHash(record.deviceTokenHash)) {
                TrustedDeviceStatus.ThisDeviceTrusted(record)
            } else {
                TrustedDeviceStatus.OtherDeviceTrusted(record)
            }
        }
    }

    constructor(context: Context, db: FirebaseFirestore, auth: FirebaseAuth? = null) : this(
        db = db,
        deviceStore = TrustedDeviceStore(context),
        auth = auth
    )

    fun evaluateStatus(record: TrustedDeviceRecord?, ownerEmail: String): TrustedDeviceStatus =
        evaluateStatus(record, ownerEmail, deviceStore)

    suspend fun fetchStatus(ownerEmail: String): Result<TrustedDeviceStatus> {
        val path = "$COLLECTION_SETTINGS/$DOC_TRUSTED_DEVICE"
        return try {
            val snap = db.collection(COLLECTION_SETTINGS).document(DOC_TRUSTED_DEVICE).get().await()
            if (!snap.exists()) {
                return Result.success(TrustedDeviceStatus.NoneRegistered)
            }
            val record = snap.toObject(
                TrustedDeviceRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(evaluateStatus(record, ownerEmail))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, path)
            Result.failure(e)
        }
    }

    suspend fun bindCurrentDevice(
        actorUid: String,
        actorUsername: String,
        ownerEmail: String,
        deviceLabel: String = AdminAuthRepository.currentClientLabel()
    ): Result<TrustedDeviceRecord> {
        val path = "$COLLECTION_SETTINGS/$DOC_TRUSTED_DEVICE"
        return try {
            val resolvedUid = auth?.currentUser?.uid ?: actorUid
            require(resolvedUid.isNotBlank()) { "Please sign in with Google first." }
            val cleanEmail = ownerEmail.trim().lowercase()
            require(cleanEmail.isNotBlank()) { "Verified Google email is required to trust a device." }
            val tokenHash = deviceStore.getOrCreateDeviceTokenHash()
            val cleanLabel = deviceLabel.trim().ifBlank { "Android Device" }.take(120)

            val docRef = db.collection(COLLECTION_SETTINGS).document(DOC_TRUSTED_DEVICE)
            val batch = db.batch()
            batch.set(
                docRef,
                mapOf(
                    "deviceTokenHash" to tokenHash,
                    "deviceLabel" to cleanLabel,
                    "ownerUid" to resolvedUid,
                    "ownerEmail" to cleanEmail,
                    "boundAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = resolvedUid,
                    actorUsername = actorUsername,
                    targetAccountKey = DOC_TRUSTED_DEVICE,
                    actionType = "TRUSTED_DEVICE_UPDATED",
                    entityId = DOC_TRUSTED_DEVICE,
                    summary = "Trusted device updated to $cleanLabel",
                    details = "Passwordless unlock restricted exclusively to this registered device."
                )
            )
            batch.commit().await()
            Result.success(
                TrustedDeviceRecord(
                    id = DOC_TRUSTED_DEVICE,
                    deviceTokenHash = tokenHash,
                    deviceLabel = cleanLabel,
                    ownerUid = resolvedUid,
                    ownerEmail = cleanEmail
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun revokeTrustedDevice(actorUid: String, actorUsername: String): Result<Unit> {
        val path = "$COLLECTION_SETTINGS/$DOC_TRUSTED_DEVICE"
        return try {
            val resolvedUid = auth?.currentUser?.uid ?: actorUid
            require(resolvedUid.isNotBlank()) { "Please sign in with Google first." }
            val docRef = db.collection(COLLECTION_SETTINGS).document(DOC_TRUSTED_DEVICE)
            val batch = db.batch()
            batch.delete(docRef)
            batch.set(
                db.collection("activity_logs").document(UUID.randomUUID().toString()),
                AdminGovernanceService.auditPayload(
                    actorUid = resolvedUid,
                    actorUsername = actorUsername,
                    targetAccountKey = DOC_TRUSTED_DEVICE,
                    actionType = "TRUSTED_DEVICE_REVOKED",
                    entityId = DOC_TRUSTED_DEVICE,
                    summary = "Trusted device revoked",
                    details = "Admin ID, password, and shared key are now required on all devices."
                )
            )
            batch.commit().await()
            deviceStore.clearLocalToken()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
