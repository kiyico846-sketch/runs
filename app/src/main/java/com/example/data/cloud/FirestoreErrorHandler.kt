package com.example.data.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val wireName: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

object FirestoreErrorHandler {
    private const val TAG = "RunsFirestoreError"

    fun handleFirestoreError(
        error: Exception,
        operationType: OperationType,
        path: String?
    ): String {
        val currentUser = runCatching { Firebase.auth.currentUser }.getOrNull()
        val providerArray = JSONArray().apply {
            currentUser?.providerData?.forEach { info ->
                put(
                    JSONObject().apply {
                        put("providerId", info.providerId)
                        put("displayName", info.displayName ?: "")
                        put("email", info.email ?: "")
                    }
                )
            }
        }
        val payload = JSONObject().apply {
            put("error", error.message ?: error::class.java.simpleName)
            put("operationType", operationType.wireName)
            put("path", path ?: "")
            put(
                "authInfo",
                JSONObject().apply {
                    put("userId", currentUser?.uid ?: "")
                    put("email", currentUser?.email ?: "")
                    put("emailVerified", currentUser?.isEmailVerified ?: false)
                    put("isAnonymous", currentUser?.isAnonymous ?: false)
                    put("tenantId", currentUser?.tenantId ?: "")
                    put("providerInfo", providerArray)
                }
            )
        }
        Log.e(TAG, "Firestore Error: $payload", error)
        return error.localizedMessage?.take(140) ?: "Falha de sincronização com a nuvem."
    }
}
