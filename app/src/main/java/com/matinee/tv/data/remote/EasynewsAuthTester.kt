package com.matinee.tv.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Verifies Easynews credentials with a lightweight authenticated HTTPS request
 * without logging or persisting credentials until verification succeeds.
 */
class EasynewsAuthTester(private val okHttpClient: OkHttpClient) {

    suspend fun verifyCredentials(username: String, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            val trimmedUser = username.trim()
            if (trimmedUser.isBlank() || password.isBlank()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Please enter both your Easynews username and password.")
                )
            }

            val credential = Credentials.basic(trimmedUser, password)
            val request = Request.Builder()
                .url("https://members.easynews.com/2.0/search/solr-search/?fly=2&safeO=1&gps=matinee&pno=1&pby=1")
                .header("Authorization", credential)
                .get()
                .build()

            try {
                okHttpClient.newCall(request).execute().use { response ->
                    when {
                        response.code == 401 || response.code == 403 -> {
                            Result.failure(
                                SecurityException("Invalid Easynews username or password.")
                            )
                        }
                        response.isSuccessful -> {
                            Result.success(Unit)
                        }
                        else -> {
                            Result.failure(
                                IOException("Easynews returned an unexpected response (${response.code}). Please try again.")
                            )
                        }
                    }
                }
            } catch (_: IOException) {
                Result.failure(
                    IOException("Unable to reach Easynews. Please check your internet connection.")
                )
            } catch (_: Exception) {
                Result.failure(
                    IOException("Unable to verify Easynews login right now. Please try again.")
                )
            }
        }
}
