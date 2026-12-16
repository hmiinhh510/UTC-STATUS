package vn.edu.uth.status.data.api

import com.google.gson.Gson
import okhttp3.OkHttpClient
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import vn.edu.uth.status.BuildConfig
import vn.edu.uth.status.data.local.SessionManager
import vn.edu.uth.status.data.model.MaintenanceLockDto
import java.util.concurrent.TimeUnit

data class ParsedApiError(
    val code: Int,
    val message: String,
    val maintenanceLock: MaintenanceLockDto? = null
)

object ApiClient {
    private val gson = Gson()

    fun create(sessionManager: SessionManager): UthApiService {
        val client = OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .writeTimeout(25, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val builder = chain.request().newBuilder()
                    .header("Accept", "application/json")
                val token = sessionManager.getToken()
                if (!token.isNullOrBlank()) {
                    builder.header("Authorization", "Bearer $token")
                    builder.header("X-Auth-Token", token)
                }
                chain.proceed(builder.build())
            }
            .build()

        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(UthApiService::class.java)
    }

    fun parseError(response: Response<*>): ParsedApiError {
        val raw = try {
            response.errorBody()?.string().orEmpty()
        } catch (_: Exception) {
            ""
        }

        if (raw.isNotBlank()) {
            try {
                @Suppress("UNCHECKED_CAST")
                val map = gson.fromJson(raw, Map::class.java) as? Map<String, Any?>
                val msg = (map?.get("error") as? String)?.takeIf { it.isNotBlank() }
                    ?: (map?.get("message") as? String)?.takeIf { it.isNotBlank() }
                    ?: "Lỗi HTTP ${response.code()}"

                if (response.code() == 503 || map?.get("locked") == true || map?.get("status") == "maintenance") {
                    val lock = try {
                        gson.fromJson(raw, MaintenanceLockDto::class.java)
                    } catch (_: Exception) {
                        MaintenanceLockDto(locked = true, message = msg)
                    }
                    return ParsedApiError(response.code(), msg, lock.copy(locked = true))
                }
                return ParsedApiError(response.code(), msg)
            } catch (_: Exception) {
                // fallback
            }
        }

        val fallback = when (response.code()) {
            401 -> "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
            403 -> "Bạn không có quyền thực hiện thao tác này."
            503 -> "Hệ thống đang được bảo trì. Vui lòng quay lại sau."
            else -> "Không thể kết nối máy chủ (HTTP ${response.code()})."
        }
        val lock = if (response.code() == 503) MaintenanceLockDto(locked = true, message = fallback) else null
        return ParsedApiError(response.code(), fallback, lock)
    }
}
