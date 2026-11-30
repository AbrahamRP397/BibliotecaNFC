package mx.edu.utez.bibliotecanfc.data

import mx.edu.utez.bibliotecanfc.BuildConfig
import okhttp3.Credentials
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.Part
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import java.util.concurrent.TimeUnit

data class LoginRequestDto(val identifier: String)
data class LoginResponseDto(val userId: String, val role: String, val authenticated: Boolean)
data class BookDto(
    val id: Long,
    val title: String,
    val author: String,
    val category: String,
    val totalCopies: Int,
    val availableCopies: Int
) {
    fun toEntity() = BookEntity(
        id = id, title = title, author = author, category = category,
        totalCopies = totalCopies, availableCopies = availableCopies
    )
}
data class CopyDto(
    @com.google.gson.annotations.SerializedName("copyId") val id: Long,
    val bookId: Long,
    val tagPayload: String?,
    val available: Boolean,
    val borrowerId: String?,
    val dueAtMillis: Long?
) {
    fun toEntity() = CopyEntity(id, bookId, tagPayload, available, borrowerId, dueAtMillis)
}
data class BookInputDto(val title: String, val author: String, val category: String)
data class TagInputDto(val tagPayload: String)
data class LoanDto(
    val id: Long = 0,
    val copyId: Long,
    val bookId: Long,
    val bookTitle: String,
    val author: String,
    val borrowerId: String,
    val borrowedAtMillis: Long,
    val dueAtMillis: Long,
    val returnedAtMillis: Long?,
    val returnedBy: String? = null,
    val borrowerName: String? = null,
    val conditionStatus: String? = null,
    val observations: String? = null
) {
    fun toSummary() = LoanSummary(id, copyId, bookId, bookTitle, author, borrowerId, borrowedAtMillis, dueAtMillis, returnedAtMillis, returnedBy, conditionStatus, observations)
}
data class BorrowRequestDto(val copyId: Long, val borrowerId: String)
data class ReturnRequestDto(val copyId: Long, val conditionStatus: String, val observations: String)
data class StudentDto(
    val id: Long,
    val matricula: String,
    val fullName: String,
    val active: Boolean,
    val activeLoanCount: Int,
    val createdAtMillis: Long
)
data class StudentInputDto(val matricula: String, val fullName: String, val password: String)
data class StudentUpdateDto(val fullName: String, val active: Boolean, val newPassword: String? = null)
data class StaffDto(
    val id: Long,
    val username: String,
    val fullName: String,
    val role: String,
    val active: Boolean,
    val createdAtMillis: Long
)
data class StaffInputDto(val username: String, val fullName: String, val role: String, val password: String)
data class StaffUpdateDto(val fullName: String, val active: Boolean, val newPassword: String? = null)

object ApiAuthState {
    @Volatile private var authorizationHeader: String? = null
    @Synchronized fun setCredentials(username: String, password: String) {
        authorizationHeader = Credentials.basic(username.trim(), password, Charsets.UTF_8)
    }
    @Synchronized fun clear() { authorizationHeader = null }
    fun currentAuthorizationHeader(): String? = authorizationHeader
}

interface LibraryApiService {
    @POST("api/auth/login") suspend fun login(@Body request: LoginRequestDto): Response<LoginResponseDto>
    @GET("api/books") suspend fun listBooks(): Response<List<BookDto>>
    @GET("api/books/{bookId}/copies") suspend fun listCopies(@Path("bookId") bookId: Long): Response<List<CopyDto>>
    @POST("api/books/{bookId}/copies") suspend fun addCopy(@Path("bookId") bookId: Long): Response<CopyDto>
    @GET("api/copies/{copyId}") suspend fun getCopy(@Path("copyId") copyId: Long): Response<CopyDto>
    @GET("api/copies/by-tag") suspend fun getCopyByTag(@Query("tagPayload") tagPayload: String): Response<CopyDto>
    @PUT("api/copies/{copyId}/tag") suspend fun bindCopyTag(@Path("copyId") copyId: Long, @Body request: TagInputDto): Response<CopyDto>

    @GET("api/books/{id}") suspend fun getBook(@Path("id") id: Long): Response<BookDto>
    @POST("api/books") suspend fun addBook(@Body request: BookInputDto): Response<BookDto>
    @PUT("api/books/{id}") suspend fun updateBook(@Path("id") id: Long, @Body request: BookInputDto): Response<BookDto>
    @GET("api/books/{id}/image") @Streaming suspend fun getBookImage(@Path("id") id: Long): Response<ResponseBody>
    @Multipart @PUT("api/books/{id}/image") suspend fun uploadBookImage(@Path("id") id: Long, @Part file: MultipartBody.Part): Response<BookDto>
    @DELETE("api/books/{id}/image") suspend fun deleteBookImage(@Path("id") id: Long): Response<Unit>
    @DELETE("api/books/{id}") suspend fun deleteBook(@Path("id") id: Long): Response<Unit>
    @GET("api/loans") suspend fun listLoans(@Query("borrowerId") borrowerId: String? = null): Response<List<LoanDto>>
    @GET("api/students") suspend fun listStudents(@Query("query") query: String? = null): Response<List<StudentDto>>
    @POST("api/students") suspend fun addStudent(@Body request: StudentInputDto): Response<StudentDto>
    @PUT("api/students/{matricula}") suspend fun updateStudent(@Path("matricula") matricula: String, @Body request: StudentUpdateDto): Response<StudentDto>
    @DELETE("api/students/{matricula}") suspend fun deactivateStudent(@Path("matricula") matricula: String): Response<Unit>
    @GET("api/staff") suspend fun listStaff(): Response<List<StaffDto>>
    @POST("api/staff") suspend fun addStaff(@Body request: StaffInputDto): Response<StaffDto>
    @PUT("api/staff/{username}") suspend fun updateStaff(@Path("username") username: String, @Body request: StaffUpdateDto): Response<StaffDto>
    @POST("api/loans") suspend fun borrow(@Body request: BorrowRequestDto): Response<LoanDto>
    @POST("api/loans/return") suspend fun returnCopy(@Body request: ReturnRequestDto): Response<LoanDto>
}

object LibraryApi {
    val service: LibraryApiService by lazy {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val credentials = ApiAuthState.currentAuthorizationHeader()
            chain.proceed(if (credentials == null) request else request.newBuilder().header("Authorization", credentials).build())
        }.connectTimeout(8, TimeUnit.SECONDS).readTimeout(12, TimeUnit.SECONDS).writeTimeout(12, TimeUnit.SECONDS).build()
        Retrofit.Builder().baseUrl(BuildConfig.LIBRARY_API_BASE_URL).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(LibraryApiService::class.java)
    }
}
