package com.omako.asmr.data.remote

import com.omako.asmr.data.remote.dto.CreatePlaylistRequestDto
import com.omako.asmr.data.remote.dto.DeletePlaylistRequestDto
import com.omako.asmr.data.remote.dto.EditPlaylistMetadataRequestDto
import com.omako.asmr.data.remote.dto.LoginRequestDto
import com.omako.asmr.data.remote.dto.ModifyPlaylistWorksRequestDto
import com.omako.asmr.data.remote.dto.PlaylistsResponseDto
import com.omako.asmr.data.remote.dto.TrackNodeDto
import com.omako.asmr.data.remote.dto.WorkDto
import com.omako.asmr.data.remote.dto.WorksResponseDto
import kotlinx.serialization.json.JsonElement
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.QueryMap
import retrofit2.http.Url

interface KikoeruApi {

    @GET("api/auth/me")
    suspend fun authMe(
        @Header("Authorization") basicOrBearerAuth: String? = null
    ): Response<JsonElement>

    @POST("api/auth/me")
    suspend fun loginWithMe(
        @Body body: LoginRequestDto
    ): Response<JsonElement>

    @POST("api/auth/login")
    suspend fun login(
        @Body body: LoginRequestDto
    ): Response<JsonElement>

    @GET("api/works")
    suspend fun getWorks(
        @QueryMap params: Map<String, String>
    ): WorksResponseDto

    @GET("api/search/{query}")
    suspend fun searchWorks(
        @Path(value = "query", encoded = true) encodedQuery: String,
        @QueryMap params: Map<String, String>
    ): WorksResponseDto

    @GET("api/search")
    suspend fun searchWorksEmpty(
        @Query("query") query: String = "",
        @QueryMap params: Map<String, String>
    ): WorksResponseDto

    @GET("api/tags/{tagId}/works")
    suspend fun getWorksByTag(
        @Path("tagId") tagId: Long,
        @QueryMap params: Map<String, String>
    ): WorksResponseDto

    @GET("api/vas/{vaName}/works")
    suspend fun getWorksByVa(
        @Path(value = "vaName", encoded = true) encodedVaName: String,
        @QueryMap params: Map<String, String>
    ): WorksResponseDto

    @GET("api/work/{workId}")
    suspend fun getWorkDetail(
        @Path("workId") workId: Long
    ): WorkDto

    @GET("api/tracks/{workId}")
    suspend fun getWorkTracks(
        @Path("workId") workId: Long
    ): List<TrackNodeDto>

    @GET("api/playlist/get-playlists")
    suspend fun getPlaylists(
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 50
    ): PlaylistsResponseDto

    @GET("api/playlist/get-playlist-works")
    suspend fun getPlaylistWorks(
        @Query("id") playlistId: String,
        @Query("page") page: Int = 1,
        @Query("pageSize") pageSize: Int = 40
    ): WorksResponseDto

    @POST("api/playlist/create-playlist")
    suspend fun createPlaylist(
        @Body body: CreatePlaylistRequestDto
    ): Response<JsonElement>

    @POST("api/playlist/delete-playlist")
    suspend fun deletePlaylist(
        @Body body: DeletePlaylistRequestDto
    ): Response<JsonElement>

    @POST("api/playlist/edit-playlist-metadata")
    suspend fun editPlaylistMetadata(
        @Body body: EditPlaylistMetadataRequestDto
    ): Response<JsonElement>

    @POST("api/playlist/update-playlist")
    suspend fun updatePlaylistFallback(
        @Body body: EditPlaylistMetadataRequestDto
    ): Response<JsonElement>

    @POST("api/playlist/add-works-to-playlist")
    suspend fun addWorksToPlaylist(
        @Body body: ModifyPlaylistWorksRequestDto
    ): Response<JsonElement>

    @POST("api/playlist/remove-works-from-playlist")
    suspend fun removeWorksFromPlaylist(
        @Body body: ModifyPlaylistWorksRequestDto
    ): Response<JsonElement>

    @GET
    suspend fun fetchRawText(@Url url: String): ResponseBody
}
