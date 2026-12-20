package io.github.icenux.ekval.sync

import java.io.IOException
import java.util.concurrent.TimeUnit
import okhttp3.Credentials
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

/** A file on the server with the tag that identifies its version. */
class RemoteFile(val text: String, val etag: String?)

/** A response that is not what the sync expects. */
class WebDavException(val error: SyncError, message: String) : IOException(message)

/**
 * The few WebDAV calls the sync needs. Only HTTPS; certificates are checked against the system's
 * store, which includes those the user added (see network_security_config.xml).
 */
class WebDav(
    private val account: SyncAccount,
    private val client: OkHttpClient = defaultClient,
    allowHttp: Boolean = false
) {
    private val folder: HttpUrl = account.folderUrl(allowHttp)
    private val file: HttpUrl = folder.newBuilder().addPathSegment(SyncAccount.FILE_NAME).build()

    /** The sync file, or null when the server has none yet. */
    fun read(): RemoteFile? = call(request(file).get()) { response ->
        when {
            response.isSuccessful -> RemoteFile(response.boundedText(), response.header("ETag"))
            response.code == HTTP_NOT_FOUND -> null
            else -> throw failure(response.code)
        }
    }

    /**
     * Writes the sync file over [replacing], the version read before. The server refuses when
     * someone else wrote in between, and this returns false. A server without version tags cannot
     * tell, so there the last writer wins.
     */
    fun write(text: String, replacing: RemoteFile?): Boolean {
        val builder = request(file).put(text.toRequestBody(JSON))
        when {
            replacing == null -> builder.header("If-None-Match", "*")
            replacing.etag != null -> builder.header("If-Match", replacing.etag)
        }
        return call(builder) { response ->
            when {
                response.isSuccessful -> true
                response.code == HTTP_PRECONDITION_FAILED -> false
                else -> throw failure(response.code)
            }
        }
    }

    /** Checks address and login, and creates the folder when it is missing. */
    fun ensureFolder() {
        val code = call(request(folder).method("PROPFIND", null).header("Depth", "0")) { it.code }
        when {
            code == HTTP_MULTI_STATUS || code in HTTP_SUCCESS -> Unit

            code == HTTP_NOT_FOUND -> {
                val created = call(request(folder).method("MKCOL", null)) { it.code }
                if (created !in HTTP_SUCCESS) throw failure(created)
            }

            else -> throw failure(code)
        }
    }

    private fun request(url: HttpUrl) = Request.Builder().url(
        url
    ).header("Authorization", Credentials.basic(account.user, account.password, Charsets.UTF_8))

    private fun <T> call(builder: Request.Builder, handle: (Response) -> T): T =
        client.newCall(builder.build()).execute().use(handle)

    private fun failure(code: Int): WebDavException = WebDavException(
        when (code) {
            HTTP_UNAUTHORIZED, HTTP_FORBIDDEN -> SyncError.AUTH
            HTTP_NOT_FOUND, HTTP_CONFLICT -> SyncError.NOT_FOUND
            else -> SyncError.SERVER
        },
        "HTTP $code"
    )

    companion object {
        private const val TIMEOUT_S = 20L
        private const val HTTP_MULTI_STATUS = 207
        private const val HTTP_UNAUTHORIZED = 401
        private const val HTTP_FORBIDDEN = 403
        private const val HTTP_NOT_FOUND = 404
        private const val HTTP_CONFLICT = 409
        private const val HTTP_PRECONDITION_FAILED = 412
        private const val MAX_BYTES = 4L * 1024 * 1024
        private val HTTP_SUCCESS = 200..299
        private val JSON = "application/json; charset=utf-8".toMediaType()

        /** Redirects are not followed: they could carry the password to another host. */
        private val defaultClient: OkHttpClient by lazy {
            OkHttpClient.Builder()
                .followRedirects(false)
                .followSslRedirects(false)
                .connectTimeout(TIMEOUT_S, TimeUnit.SECONDS)
                .readTimeout(TIMEOUT_S, TimeUnit.SECONDS)
                .writeTimeout(TIMEOUT_S, TimeUnit.SECONDS)
                .build()
        }

        private fun Response.boundedText(): String {
            val source = body.source()
            if (!source.request(MAX_BYTES + 1) || source.buffer.size <= MAX_BYTES) return body.string()
            throw WebDavException(SyncError.INVALID, "sync file too large")
        }

        /** [server] is an address the sync can use: it parses and it is HTTPS. */
        fun isHttpsAddress(server: String): Boolean = server.trim().toHttpUrlOrNull()?.isHttps == true

        /**
         * The folder's address: the server with the folder's segments added. Only HTTPS; [allowHttp]
         * exists for tests against a local server.
         */
        fun SyncAccount.folderUrl(allowHttp: Boolean = false): HttpUrl {
            val base = server.trim().toHttpUrlOrNull()
                ?: throw WebDavException(SyncError.NOT_HTTPS, "not an address")
            if (!base.isHttps && !allowHttp) throw WebDavException(SyncError.NOT_HTTPS, "only HTTPS")
            val builder = base.newBuilder()
            // An address that ends in a slash has an empty last segment; drop it before adding the folder.
            if (base.pathSegments.lastOrNull() == "") builder.removePathSegment(base.pathSegments.size - 1)
            folder.split('/').filter { it.isNotBlank() }.forEach { builder.addPathSegment(it) }
            return builder.build()
        }
    }
}
