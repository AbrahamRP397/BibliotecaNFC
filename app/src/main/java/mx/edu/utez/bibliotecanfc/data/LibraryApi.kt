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

data class LoginRequestDto(val identifier: String, val role: String)
data class LoginResponseDto(val userId: String, val role: String, val authenticated: Boolean)
data class BookDto(
    val id: Long,
    val title: String,
    val author: String,
    val category: String,
    val tagPayload: String?,
    val available: Boolean,
    val borrowerId: String?,
    val dueAtMillis: Long?
) {
    fun toEntity() = BookEntity(id, title, author, category, tagPayload, available, borrowerId, dueAtMillis)
}
data class BookInputDto(val title: String, val author: String, val category: String)
data class TagInputDto(val tagPayload: String)
data class LoanDto(
    val id: Long,
    val bookId: Long,
    val bookTitle: String,
    val author: String,
    val borrowerId: String,
    val borrowedAtMillis: Long,
    val dueAtMillis: Long,
    val returnedAtMillis: Long?
) {
    fun toSummary() = LoanSummary(id, bookId, bookTitle, author, borrowerId, borrowedAtMillis, dueAtMillis, returnedAtMillis)
}
data class BorrowRequestDto(val bookId: Long, val borrowerId: String)
data class ReturnRequestDto(val bookId: Long)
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

object ApiAuthState {
    @Volatile private var authorizationHeader: String? = null

    @Synchronized
    fun setCredentials(username: String, password: String) {
        authorizationHeader = Credentials.basic(username.trim(), password, Charsets.UTF_8)
    }

    @Synchronized
    fun clear() {
        authorizationHeader = null
    }

    fun currentAuthorizationHeader(): String? = authorizationHeader
}

interface LibraryApiService {
    @POST("api/auth/login")
    suspend fun login(@Body request: LoginRequestDto): Response<LoginResponseDto>

    @GET("api/books")
    suspend fun listBooks(): Response<List<BookDto>>

    @GET("api/books/{id}")
    suspend fun getBook(@Path("id") id: Long): Response<BookDto>

    @POST("api/books")
    suspend fun addBook(@Body request: BookInputDto): Response<BookDto>

    @PUT("api/books/{id}")
    suspend fun updateBook(@Path("id") id: Long, @Body request: BookInputDto): Response<BookDto>

    @GET("api/books/{id}/image")
    @Streaming
    suspend fun getBookImage(@Path("id") id: Long): Response<ResponseBody>

    @Multipart
    @PUT("api/books/{id}/image")
    suspend fun uploadBookImage(@Path("id") id: Long, @Part file: MultipartBody.Part): Response<BookDto>

    @DELETE("api/books/{id}/image")
    suspend fun deleteBookImage(@Path("id") id: Long): Response<Unit>

    @PUT("api/books/{id}/tag")
    suspend fun bindTag(@Path("id") id: Long, @Body request: TagInputDto): Response<BookDto>

    @DELETE("api/books/{id}")
    suspend fun deleteBook(@Path("id") id: Long): Response<Unit>

    @GET("api/loans")
    suspend fun listLoans(@Query("borrowerId") borrowerId: String? = null): Response<List<LoanDto>>

    @GET("api/students")
    suspend fun listStudents(@Query("query") query: String? = null): Response<List<StudentDto>>

    @POST("api/students")
    suspend fun addStudent(@Body request: StudentInputDto): Response<StudentDto>

    @PUT("api/students/{matricula}")
    suspend fun updateStudent(@Path("matricula") matricula: String, @Body request: StudentUpdateDto): Response<StudentDto>

    @DELETE("api/students/{matricula}")
    suspend fun deactivateStudent(@Path("matricula") matricula: String): Response<Unit>

    @POST("api/loans")
    suspend fun borrow(@Body request: BorrowRequestDto): Response<LoanDto>

    @POST("api/loans/return")
    suspend fun returnBook(@Body request: ReturnRequestDto): Response<LoanDto>
}

object LibraryApi {
    val service: LibraryApiService by lazy {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val credentials = ApiAuthState.currentAuthorizationHeader()
                val authenticatedRequest = if (credentials == null) request else
                    request.newBuilder().header("Authorization", credentials).build()
                chain.proceed(authenticatedRequest)
            }
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .writeTimeout(12, TimeUnit.SECONDS)
            .build()
        Retrofit.Builder()
            .baseUrl(BuildConfig.LIBRARY_API_BASE_URL)
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(LibraryApiService::class.java)
    }
}
