package lab3.svag.chat.network

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.RequestBody.Companion.toRequestBody
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import lab3.svag.chat.data.*
import java.util.concurrent.TimeUnit

object ApiFactory {
    const val BASE = "https://faerytea.name/"
    const val WS_BASE = "wss://faerytea.name/ws/"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .pingInterval(30, TimeUnit.SECONDS)
            .build()
    }

    private val retrofit: Retrofit by lazy {
        Retrofit.Builder()
            .baseUrl(BASE)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create(appGson))
            .build()
    }

    val api: ChatApi by lazy { retrofit.create(ChatApi::class.java) }
    val okHttp: OkHttpClient get() = client
}

fun textMessageRequestBody(from: String, to: String, text: String) =
    buildTextMessageJson(from, to, text)
        .toRequestBody("application/json; charset=utf-8".toMediaType())
