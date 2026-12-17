package com.omako.asmr.data.repository

import com.omako.asmr.core.config.ConfigRepository
import com.omako.asmr.core.config.HostNormalizer
import com.omako.asmr.data.remote.KikoeruApi
import com.omako.asmr.data.remote.dto.toDomain
import com.omako.asmr.domain.model.WorkItem
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

data class CatalogPageResult(
    val works: List<WorkItem>,
    val currentPage: Int,
    val pageSize: Int,
    val totalCount: Int
) {
    val totalPages: Int
        get() = if (pageSize <= 0) 1 else ((totalCount + pageSize - 1) / pageSize).coerceAtLeast(1)
}

enum class CatalogOrder(val apiValue: String, val label: String) {
    CREATE_DATE("create_date", "Create Date"),
    DL_COUNT("dl_count", "Downloads"),
    RATING("rating", "Rating"),
    REVIEW_COUNT("review_count", "Reviews"),
    PRICE("price", "Price")
}

@Singleton
class CatalogRepository @Inject constructor(
    private val api: KikoeruApi,
    private val configRepository: ConfigRepository
) {
    suspend fun browseWorks(
        query: String = "",
        tagId: Long? = null,
        vaName: String? = null,
        order: CatalogOrder = CatalogOrder.CREATE_DATE,
        sortDesc: Boolean = true,
        page: Int = 1,
        subtitledOnly: Boolean = false
    ): CatalogPageResult {
        val cfg = configRepository.current()
        val host = HostNormalizer.normalize(cfg.serverUrl)
        val isOfficial = HostNormalizer.isOfficial(host)

        val params = buildCatalogQueryParams(
            isOfficial = isOfficial,
            order = order,
            sortDesc = sortDesc,
            page = page,
            subtitledOnly = subtitledOnly
        )

        val response = when {
            tagId != null -> api.getWorksByTag(tagId, params)
            !vaName.isNullOrBlank() -> {
                val vaQuery = "\$va:${vaName.trim()}\$"
                val encodedVaQuery = URLEncoder.encode(vaQuery, "UTF-8").replace("+", "%20")
                try {
                    api.searchWorks(encodedVaQuery, params)
                } catch (_: Throwable) {
                    val encodedVa = URLEncoder.encode(vaName.trim(), "UTF-8").replace("+", "%20")
                    api.getWorksByVa(encodedVa, params)
                }
            }
            query.isNotBlank() -> {
                val cleanQuery = query.trim()
                val encodedQuery = URLEncoder.encode(cleanQuery, "UTF-8").replace("+", "%20")
                try {
                    api.searchWorks(encodedQuery, params)
                } catch (httpEx: retrofit2.HttpException) {
                    if (httpEx.code() == 400 || httpEx.code() == 404) {
                        api.searchWorksEmpty(query = cleanQuery, params = params)
                    } else {
                        throw httpEx
                    }
                }
            }
            else -> api.getWorks(params)
        }

        val items = response.works.map { it.toDomain(host) }
        return CatalogPageResult(
            works = items,
            currentPage = response.pagination.currentPage.coerceAtLeast(1),
            pageSize = response.pagination.pageSize.coerceAtLeast(1),
            totalCount = response.pagination.totalCount.coerceAtLeast(items.size)
        )
    }

    companion object {
        fun buildCatalogQueryParams(
            isOfficial: Boolean,
            order: CatalogOrder,
            sortDesc: Boolean,
            page: Int,
            subtitledOnly: Boolean
        ): Map<String, String> {
            val sortStr = if (sortDesc) "desc" else "asc"
            return if (isOfficial) {
                mapOf(
                    "order" to order.apiValue,
                    "sort" to sortStr,
                    "page" to page.coerceAtLeast(1).toString(),
                    "pageSize" to "40",
                    "subtitle" to if (subtitledOnly) "1" else "0",
                    "seed" to "21",
                    "includeTranslationWorks" to "true"
                )
            } else {
                val mappedOrder = if (order == CatalogOrder.CREATE_DATE || order.apiValue == "nsfw") {
                    "release"
                } else {
                    order.apiValue
                }
                buildMap {
                    put("order", mappedOrder)
                    put("sort", sortStr)
                    put("page", page.coerceAtLeast(1).toString())
                    put("pageSize", "24")
                    if (subtitledOnly) {
                        put("lyric", "local")
                    }
                }
            }
        }
    }
}
