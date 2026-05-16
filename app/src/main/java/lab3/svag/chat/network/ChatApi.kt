package lab3.svag.chat.network

import okhttp3.ResponseBody
import retrofit2.http.*
import lab3.svag.chat.data.*

interface ChatApi {
    @POST("login")
    suspend fun login(@Body body: LoginRequest): ResponseBody

    @POST("logout")
    suspend fun logout(@Header("X-Auth-Token") token: String)

    @GET("channels")
    suspend fun channels(@Header("X-Auth-Token") token: String): List<String>

    @GET("channel/{name}")
    suspend fun channelMessages(
        @Header("X-Auth-Token") token: String,
        @Path("name") name: String,
        @Query("limit") limit: Int = 20,
        @Query("lastKnownId") lastKnownId: String? = null,
        @Query("reverse") reverse: Boolean = false
    ): List<ChatMessage>

    @GET("inbox/{name}")
    suspend fun inboxMessages(
        @Header("X-Auth-Token") token: String,
        @Path("name") name: String,
        @Query("limit") limit: Int = 20,
        @Query("lastKnownId") lastKnownId: String? = null,
        @Query("reverse") reverse: Boolean = false
    ): List<ChatMessage>

    @POST("messages")
    suspend fun sendMessage(
        @Header("X-Auth-Token") token: String,
        @Body body: okhttp3.RequestBody
    ): ResponseBody

    @Multipart
    @POST("messages")
    suspend fun sendImage(
        @Header("X-Auth-Token") token: String,
        @Part picture: okhttp3.MultipartBody.Part,
        @Part("msg") msg: okhttp3.RequestBody
    ): ResponseBody
}
