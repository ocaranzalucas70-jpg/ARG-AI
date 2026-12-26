
package com.argai.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class YouTubeVideo(
    val id: String,
    val title: String,
    val description: String,
    val channel: String,
    val thumbnail: String
)

data class YouTubePlaylist(
    val id: String,
    val title: String
)

object YouTubeManager {

    private const val BASE_URL =
        "https://www.googleapis.com/youtube/v3"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    /**
     * Busca videos mediante YouTube Data API v3.
     */
    suspend fun searchVideos(
        apiKey: String,
        query: String,
        maxResults: Int = 10
    ): List<YouTubeVideo> {

        require(apiKey.isNotBlank()) {
            "Falta la API Key de YouTube."
        }

        require(query.isNotBlank()) {
            "Escribí qué video querés buscar."
        }

        val url = "$BASE_URL/search".toHttpUrl()
            .newBuilder()
            .addQueryParameter("part", "snippet")
            .addQueryParameter("type", "video")
            .addQueryParameter("q", query)
            .addQueryParameter(
                "maxResults",
                maxResults.coerceIn(1, 50).toString()
            )
            .addQueryParameter("key", apiKey)
            .build()

        val request = Request.Builder()
            .url(url)
            .get()
            .build()

        return execute(request) { json ->

            val items = json.getJSONArray("items")
            val videos = mutableListOf<YouTubeVideo>()

            for (i in 0 until items.length()) {

                val item = items.getJSONObject(i)
                val idObject = item.getJSONObject("id")
                val snippet = item.getJSONObject("snippet")

                val videoId = idObject.optString("videoId")

                if (videoId.isNotBlank()) {
                    val thumbnails =
                        snippet.optJSONObject("thumbnails")

                    val thumbnail = thumbnails
                        ?.optJSONObject("high")
                        ?.optString("url")
                        ?: ""

                    videos.add(
                        YouTubeVideo(
                            id = videoId,
                            title = snippet.optString("title"),
                            description = snippet.optString("description"),
                            channel = snippet.optString("channelTitle"),
                            thumbnail = thumbnail
                        )
                    )
                }
            }

            videos
        }
    }

    /**
     * Abre un video en la aplicación YouTube.
     * Si no está instalada, intenta abrirlo en el navegador.
     */
    fun openVideo(
        context: Context,
        videoId: String
    ) {
        require(videoId.isNotBlank())

        val appIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("vnd.youtube:$videoId")
        )

        val browserIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://www.youtube.com/watch?v=$videoId")
        )

        try {
            context.startActivity(appIntent)
        } catch (_: Exception) {
            context.startActivity(browserIntent)
        }
    }

    /**
     * Crea una playlist usando OAuth 2.0.
     * accessToken debe proceder de una autorización real del usuario.
     */
    suspend fun createPlaylist(
        accessToken: String,
        title: String,
        description: String = "",
        isPrivate: Boolean = true
    ): YouTubePlaylist {

        require(accessToken.isNotBlank()) {
            "Falta el token OAuth."
        }

        require(title.isNotBlank()) {
            "La playlist necesita un título."
        }

        val body = JSONObject().apply {
            put(
                "snippet",
                JSONObject().apply {
                    put("title", title)
                    put("description", description)
                }
            )

            put(
                "status",
                JSONObject().apply {
                    put(
                        "privacyStatus",
                        if (isPrivate) "private" else "public"
                    )
                }
            )
        }

        val url = "$BASE_URL/playlists?part=snippet,status"

        val request = Request.Builder()
            .url(url)
            .addHeader(
                "Authorization",
                "Bearer $accessToken"
            )
            .post(
                body.toString().toRequestBody(
                    "application/json; charset=utf-8".toMediaType()
                )
            )
            .build()

        return execute(request) { json ->
            YouTubePlaylist(
                id = json.getString("id"),
                title = json.getJSONObject("snippet")
                    .optString("title")
            )
        }
    }

    /**
     * Agrega un video a una playlist.
     * Requiere autorización OAuth con permiso de administración.
     */
    suspend fun addVideoToPlaylist(
        accessToken: String,
        playlistId: String,
        videoId: String
    ): Boolean {

        require(accessToken.isNotBlank())
        require(playlistId.isNotBlank())
        require(videoId.isNotBlank())

        val body = JSONObject().apply {
            put(
                "snippet",
                JSONObject().apply {
                    put("playlistId", playlistId)

                    put(
                        "resourceId",
                        JSONObject().apply {
                            put("kind", "youtube#video")
                            put("videoId", videoId)
                        }
                    )
                }
            )
        }

        val url = "$BASE_URL/playlistItems?part=snippet"

        val request = Request.Builder()
            .url(url)
            .addHeader(
                "Authorization",
                "Bearer $accessToken"
            )
            .post(
                body.toString().toRequestBody(
                    "application/json; charset=utf-8".toMediaType()
                )
            )
            .build()

        return execute(request) {
            true
        }
    }

    /**
     * Ejecuta solicitudes HTTP y procesa la respuesta JSON.
     */
    private suspend fun <T> execute(
        request: Request,
        parser: (JSONObject) -> T
    ): T {

        return kotlinx.coroutines.withContext(
            kotlinx.coroutines.Dispatchers.IO
        ) {

            client.newCall(request).execute().use { response ->

                val responseBody = response.body?.string()
                    ?: throw IOException("Respuesta vacía de YouTube.")

                if (!response.isSuccessful) {
                    val message = try {
                        JSONObject(responseBody)
                            .getJSONObject("error")
                            .optString("message")
                    } catch (_: Exception) {
                        "Error HTTP ${response.code}"
                    }

                    throw IOException(message)
                }

                parser(JSONObject(responseBody))
            }
        }
    }
}
