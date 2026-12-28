package code.name.monkey.retromusic.network

import code.name.monkey.retromusic.util.PreferenceUtil
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.IOException

class NetworkDisabledException : IOException("Network access is disabled by the user")

class NetworkPolicy(
    private val enabled: () -> Boolean
) {
    fun ensureAllowed() {
        val allowed = try {
            enabled()
        } catch (_: Exception) {
            false
        }
        if (!allowed) throw NetworkDisabledException()
    }

    companion object {
        @JvmStatic
        fun isEnabled(): Boolean = try {
            PreferenceUtil.networkMetadataEnabled
        } catch (_: Exception) {
            false
        }
    }
}

class NetworkPolicyInterceptor(
    private val policy: NetworkPolicy = NetworkPolicy { NetworkPolicy.isEnabled() }
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        policy.ensureAllowed()
        return chain.proceed(chain.request())
    }
}

fun OkHttpClient.Builder.withNetworkPolicy(): OkHttpClient.Builder {
    val interceptor = NetworkPolicyInterceptor()
    return addInterceptor(interceptor)
        .addNetworkInterceptor(interceptor)
}
