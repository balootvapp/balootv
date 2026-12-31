package com.nuvio.tv.core.tmdb

import android.util.Log
import com.nuvio.tv.BuildConfig
import com.nuvio.tv.balootv.episodios.NumeracionTmdb
import com.nuvio.tv.balootv.ficha.EscenaCreditos
import com.nuvio.tv.balootv.ficha.Saga
import com.nuvio.tv.balootv.idioma.CamposTmdb
import com.nuvio.tv.balootv.idioma.ImagenConLetras
import com.nuvio.tv.balootv.idioma.ReglaEspana
import com.nuvio.tv.balootv.idioma.ReglaFalta
import com.nuvio.tv.balootv.idioma.RegionContenido
import com.nuvio.tv.balootv.idioma.conVueltas
import com.nuvio.tv.balootv.idioma.juntarPorId
import com.nuvio.tv.balootv.idioma.legible
import com.nuvio.tv.data.remote.api.TmdbApi
import com.nuvio.tv.data.remote.api.TmdbCollectionPart
import com.nuvio.tv.data.remote.api.TmdbDetailsResponse
import com.nuvio.tv.data.remote.api.TmdbDiscoverResult
import com.nuvio.tv.data.remote.api.TmdbEpisode
import com.nuvio.tv.data.remote.api.TmdbImage
import com.nuvio.tv.data.remote.api.TmdbRecommendationResult
import com.nuvio.tv.data.remote.api.TmdbVideoResult
import com.nuvio.tv.domain.model.ContentType
import com.nuvio.tv.domain.model.MetaCompany
import com.nuvio.tv.domain.model.MetaPreview
import com.nuvio.tv.domain.model.MetaTrailer
import com.nuvio.tv.domain.model.PosterShape
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private const val TAG = "TmdbMetadataService"
private val TMDB_API_KEY = BuildConfig.TMDB_API_KEY
private const val TMDB_TRAILER_FALLBACK_LANGUAGE = "en-US"
private const val TMDB_SEASON_REQUEST_CONCURRENCY = 4
private val YOUTUBE_VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")

@Singleton
class TmdbMetadataService(
    private val tmdbApi: TmdbApi,
    private val ioDispatcher: CoroutineDispatcher
) {
    @Inject
    constructor(tmdbApi: TmdbApi) : this(tmdbApi, Dispatchers.IO)

    // In-memory caches
    private val enrichmentCache = ConcurrentHashMap<String, TmdbEnrichment>()
    private val episodeCache = ConcurrentHashMap<String, Map<Pair<Int, Int>, TmdbEpisodeEnrichment>>()
    private val recuentoCache = ConcurrentHashMap<String, Map<Int, Int>>()
    private val enrichmentInFlight = ConcurrentHashMap<String, CompletableDeferred<TmdbEnrichment?>>()
    private val episodeInFlight = ConcurrentHashMap<String, CompletableDeferred<Map<Pair<Int, Int>, TmdbEpisodeEnrichment>>>()
    private val moreLikeThisCache = ConcurrentHashMap<String, List<MetaPreview>>()
    private val entityHeaderCache = ConcurrentHashMap<String, TmdbEntityHeader>()
    private val entityRailCache = ConcurrentHashMap<String, List<MetaPreview>>()
    private val entityBrowseCache = ConcurrentHashMap<String, TmdbEntityBrowseData>()

    suspend fun fetchEnrichment(
        tmdbId: String,
        contentType: ContentType,
        language: String = "en"
    ): TmdbEnrichment? =
        withContext(ioDispatcher) {
            val normalizedLanguage = normalizeTmdbLanguage(language)
            val cacheKey = "$tmdbId:${contentType.name}:$normalizedLanguage"
            enrichmentCache[cacheKey]?.let { return@withContext it }
            enrichmentInFlight[cacheKey]?.let { return@withContext it.await() }

            val numericId = tmdbId.toIntOrNull() ?: return@withContext null
            val requestDeferred = CompletableDeferred<TmdbEnrichment?>()
            enrichmentInFlight.putIfAbsent(cacheKey, requestDeferred)?.let { existing ->
                return@withContext existing.await()
            }
            val tmdbType = when (contentType) {
                ContentType.SERIES, ContentType.TV -> "tv"
                else -> "movie"
            }

            try {
                val region = RegionContenido.deIdiomaTmdb(normalizedLanguage)
                val includeImageLanguage = buildString {
                    append(normalizedLanguage.substringBefore("-"))
                    append(",")
                    append(normalizedLanguage)
                    append(",en,null")
                }

                // Fetch details, images, alt titles, and trailers in parallel. BalooTV: sin el reparto, que no se dibuja.
                val (porIdioma, images, ageRating, altTitles, trailers) = coroutineScope {
                    val detailsDeferred = async {
                        val ficha = if (region.vueltas.isNotEmpty()) {
                            // En latino, las imágenes vienen también con ella, con los carteles: para saber si son los de España ([ReglaEspana]).
                            when (tmdbType) {
                                "tv" -> tmdbApi.getTvDetails(numericId, TMDB_API_KEY, normalizedLanguage, "images", includeImageLanguage)
                                else -> tmdbApi.getMovieDetails(numericId, TMDB_API_KEY, normalizedLanguage, "keywords,images", includeImageLanguage)
                            }.body()
                        } else when (tmdbType) {
                            "tv" -> tmdbApi.getTvDetails(numericId, TMDB_API_KEY, normalizedLanguage)
                            // BalooTV (C6): las palabras clave vienen en la misma petición, para la escena poscréditos.
                            else -> tmdbApi.getMovieDetails(numericId, TMDB_API_KEY, normalizedLanguage, appendToResponse = "keywords")
                        }.body()
                        ficha?.let { conVueltas(region, it, { f -> fichaJunta(f)?.let(ReglaFalta::algo) == true }) { idioma ->
                            when (tmdbType) {
                                "tv" -> tmdbApi.getTvDetails(numericId, TMDB_API_KEY, idioma)
                                else -> tmdbApi.getMovieDetails(numericId, TMDB_API_KEY, idioma)
                            }.body()
                        } }
                    }
                    val imagesDeferred = async {
                        if (region.vueltas.isNotEmpty()) null else when (tmdbType) {
                            "tv" -> tmdbApi.getTvImages(numericId, TMDB_API_KEY, includeImageLanguage)
                            else -> tmdbApi.getMovieImages(numericId, TMDB_API_KEY, includeImageLanguage)
                        }.body()
                    }
                    val ageRatingDeferred = async {
                        when (tmdbType) {
                            "tv" -> {
                                val ratings = tmdbApi.getTvContentRatings(numericId, TMDB_API_KEY).body()?.results.orEmpty()
                                selectTvAgeRating(ratings, normalizedLanguage)
                            }
                            else -> {
                                val releases = tmdbApi.getMovieReleaseDates(numericId, TMDB_API_KEY).body()?.results.orEmpty()
                                selectMovieAgeRating(releases, normalizedLanguage)
                            }
                        }
                    }
                    val altTitlesDeferred = async {
                        runCatching {
                            val resp = when (tmdbType) {
                                "tv" -> tmdbApi.getTvAlternativeTitles(numericId, TMDB_API_KEY).body()
                                else -> tmdbApi.getMovieAlternativeTitles(numericId, TMDB_API_KEY).body()
                            }
                            (resp?.movieTitles ?: resp?.tvTitles).orEmpty()
                                .mapNotNull { it.title?.trim()?.takeIf(String::isNotBlank) }
                        }.getOrDefault(emptyList())
                    }
                    val trailersDeferred = async {
                        fetchTmdbTrailers(
                            tmdbId = numericId,
                            tmdbType = tmdbType,
                            preferredLanguage = normalizedLanguage
                        )
                    }
                    Quintuple(
                        detailsDeferred.await(),
                        imagesDeferred.await(),
                        ageRatingDeferred.await(),
                        altTitlesDeferred.await(),
                        trailersDeferred.await()
                    )
                }

                val details = porIdioma?.porOrden?.first()
                // BalooTV: en latino, el título, la sinopsis y el cartel salen de aquí, campo a campo. En castellano es null.
                val junta = porIdioma?.takeIf { region.vueltas.isNotEmpty() }?.let { fichaJunta(it.porOrden) }

                val genres = details?.genres?.mapNotNull { genre ->
                    genre.name.trim().takeIf { name -> name.isNotBlank() }
                } ?: emptyList()
                val description = (if (junta != null) junta.sinopsis else details?.overview)?.takeIf { it.isNotBlank() }
                val status = details?.status?.trim()?.takeIf { it.isNotBlank() }
                val releaseInfo = if (tmdbType == "tv") {
                    details?.firstAirDate.yearPart()?.let { startYear ->
                        buildShowYearRange(startYear, details?.lastAirDate.yearPart(), status)
                    }
                } else {
                    details?.releaseDate.yearPart()
                }
                val rating = details?.voteAverage
                val runtime = details?.runtime ?: details?.episodeRunTime?.firstOrNull()
                val countries = details?.productionCountries
                    ?.mapNotNull { it.iso31661?.trim()?.uppercase()?.takeIf { code -> code.isNotBlank() } }
                    ?.takeIf { it.isNotEmpty() }
                    ?: details?.originCountry?.takeIf { it.isNotEmpty() }
                val language = details?.originalLanguage?.takeIf { it.isNotBlank() }
                val rawLocalizedTitle = (details?.title ?: details?.name)?.takeIf { it.isNotBlank() }
                val originalTitle = (details?.originalTitle ?: details?.originalName)
                    ?.trim()?.takeIf { it.isNotBlank() }

                // If TMDB returned the original title because no translation
                // exists for the user's language, treat as no localized title
                // so the caller keeps the addon-provided title instead.
                val droppedUntranslatedTitle = rawLocalizedTitle != null &&
                    originalTitle != null &&
                    rawLocalizedTitle == originalTitle &&
                    !normalizedLanguage.startsWith("en") &&
                    language != null &&
                    !normalizedLanguage.startsWith(language)
                var localizedTitle = if (droppedUntranslatedTitle) null else rawLocalizedTitle
                val isCjkLanguage = normalizedLanguage.startsWith("ja") ||
                    normalizedLanguage.startsWith("ko") ||
                    normalizedLanguage.startsWith("zh")
                if (junta != null) {
                    // Un título mexicano igual que el original, si la traducción existe, se queda. El inglés ya se ha pedido si hacía falta.
                    localizedTitle = junta.takeUnless(ReglaFalta::titulo)?.titulo
                } else if (
                    normalizedLanguage != "en" &&
                    !isCjkLanguage &&
                    containsCjkOrHangul(localizedTitle ?: originalTitle ?: "")
                ) {
                    val englishTitle = runCatching {
                        when (tmdbType) {
                            "tv" -> tmdbApi.getTvDetails(numericId, TMDB_API_KEY, "en").body()
                            else -> tmdbApi.getMovieDetails(numericId, TMDB_API_KEY, "en").body()
                        }?.let { englishDetails ->
                            (englishDetails.title ?: englishDetails.name)
                                ?.trim()
                                ?.takeIf { it.isNotBlank() && !containsCjkOrHangul(it) }
                        }
                    }.getOrNull()
                    localizedTitle = resolveDisplayLabel(
                        localized = rawLocalizedTitle,
                        original = originalTitle,
                        fallbackEnglish = englishTitle,
                        preferredLanguage = normalizedLanguage
                    )
                }
                val productionCompanies = details?.productionCompanies
                    .orEmpty()
                    .mapNotNull { company ->
                        val name = company.name?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        MetaCompany(
                            name = name,
                            logo = buildImageUrl(company.logoPath, size = "w300"),
                            tmdbId = company.id
                        )
                    }
                val networks = details?.networks
                    .orEmpty()
                    .mapNotNull { network ->
                        val name = network.name?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                        MetaCompany(
                            name = name,
                            logo = buildImageUrl(network.logoPath, size = "w300"),
                            tmdbId = network.id
                        )
                    }
                val logos = images?.logos ?: details?.images?.logos
                val carteles = details?.images?.posters.conLetras()
                val hayQueMirar = details != null && ReglaEspana.hayQueMirar(details.campos(), logos.conLetras(), junta?.cartel, carteles, region)
                val enEspana = if (hayQueMirar) porIdioma?.enEspana ?: runCatching {
                    when (tmdbType) {
                        "tv" -> tmdbApi.getTvDetails(numericId, TMDB_API_KEY, RegionContenido.ESPANA)
                        else -> tmdbApi.getMovieDetails(numericId, TMDB_API_KEY, RegionContenido.ESPANA)
                    }.body()
                }.getOrNull() else null
                val otroNombre = enEspana != null && ReglaEspana.otroNombre(details!!.campos(), enEspana.title ?: enEspana.name)
                val poster = buildImageUrl(
                    if (junta != null) ReglaEspana.cartel(junta.cartel, carteles, region, otroNombre) else details?.posterPath,
                    size = "w500"
                )
                val backdrop = buildImageUrl(details?.backdropPath, size = "w1280")

                val collectionId = details?.belongsToCollection?.id
                val collectionName = details?.belongsToCollection?.name
                val escenaCreditos = EscenaCreditos.de(details?.keywords?.keywords.orEmpty())

                val logoPath = logos?.let {
                    selectBestLocalizedImagePath(it, normalizedLanguage, otroNombre)
                }

                val logo = buildImageUrl(logoPath, size = "w500")

                if (
                    genres.isEmpty() && description == null && backdrop == null && logo == null &&
                    poster == null &&
                    releaseInfo == null && rating == null && runtime == null && countries.isNullOrEmpty() && language == null &&
                    productionCompanies.isEmpty() && networks.isEmpty() && ageRating == null && status == null &&
                    trailers.isEmpty()
                ) {
                    return@withContext null
                }

                val enrichment = TmdbEnrichment(
                    localizedTitle = localizedTitle,
                    description = description,
                    genres = genres,
                    backdrop = backdrop,
                    logo = logo,
                    poster = poster,
                    releaseInfo = releaseInfo,
                    rating = rating,
                    runtimeMinutes = runtime,
                    productionCompanies = productionCompanies,
                    networks = networks,
                    ageRating = ageRating,
                    status = status,
                    countries = countries,
                    language = language,
                    collectionId = collectionId,
                    collectionName = collectionName,
                    originalTitle = originalTitle,
                    alternativeTitles = altTitles,
                    trailers = trailers,
                    escenaCreditos = escenaCreditos
                )
                // Si una vuelta no ha contestado, no se guarda, para volver a pedirla la próxima vez.
                if (porIdioma?.completo != false && (!hayQueMirar || enEspana != null)) enrichmentCache[cacheKey] = enrichment
                requestDeferred.complete(enrichment)
                enrichment
            } catch (e: CancellationException) {
                requestDeferred.cancel(e)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to fetch TMDB enrichment: ${e.message}", e)
                requestDeferred.complete(null)
                null
            } finally {
                if (!requestDeferred.isCompleted) {
                    requestDeferred.complete(null)
                }
                enrichmentInFlight.remove(cacheKey, requestDeferred)
            }
        }

    /**
     * BalooTV: solo el logotipo del título, con la misma elección que la ficha ([fetchEnrichment]) y una sola
     * petición (`/images`), o dos en latino si el que toca es el de España, para saber si allí se llama igual. Si la ficha ya se abrió y lo tiene, sale de lo que ella guardó; si no lo tiene se pregunta,
     * porque la ficha no distingue «no hay» de «ha fallado». Null si TMDB no tiene logotipo; un fallo de red o del
     * servidor lanza, para que quien lo pida no lo recuerde como «sin logotipo».
     */
    suspend fun fetchLogo(tmdbId: String, contentType: ContentType, language: String = "es-ES"): String? =
        withContext(ioDispatcher) {
            val normalizedLanguage = normalizeTmdbLanguage(language)
            enrichmentCache["$tmdbId:${contentType.name}:$normalizedLanguage"]?.logo?.let { return@withContext it }
            val numericId = tmdbId.toIntOrNull() ?: return@withContext null
            val includeImageLanguage = "${normalizedLanguage.substringBefore("-")},$normalizedLanguage,en,null"
            val respuesta = when (contentType) {
                ContentType.SERIES, ContentType.TV -> tmdbApi.getTvImages(numericId, TMDB_API_KEY, includeImageLanguage)
                else -> tmdbApi.getMovieImages(numericId, TMDB_API_KEY, includeImageLanguage)
            }
            if (respuesta.code() == 404) return@withContext null
            if (!respuesta.isSuccessful) throw java.io.IOException("TMDB ${respuesta.code()}")
            val logos = respuesta.body()?.logos.orEmpty()
            val logoPath = selectBestLocalizedImagePath(logos, normalizedLanguage)
            val region = RegionContenido.deIdiomaTmdb(normalizedLanguage)
            if (logos.none { it.filePath == logoPath && region.apartada(it.iso6391, it.iso31661) }) return@withContext buildImageUrl(logoPath, size = "w500")
            val ficha = when (contentType) {
                ContentType.SERIES, ContentType.TV -> tmdbApi.getTvDetails(numericId, TMDB_API_KEY, normalizedLanguage, "translations")
                else -> tmdbApi.getMovieDetails(numericId, TMDB_API_KEY, normalizedLanguage, "translations")
            }
            val otroNombre = ficha.body()?.takeIf { ficha.isSuccessful }?.otroNombreEnEspana() ?: throw java.io.IOException("TMDB ${ficha.code()}")
            buildImageUrl(selectBestLocalizedImagePath(logos, normalizedLanguage, otroNombre), size = "w500")
        }

    /**
     * De una lista en latino, los que hay que mirar: en España se llaman de otra manera y llevan el mismo cartel. [aqui]: los títulos de la lista;
     * [enEspana]: la misma en castellano. En los dos, por id.
     */
    private fun conCartelDudoso(aqui: Map<Int, CamposTmdb>, enEspana: Map<Int, CamposTmdb>): Set<Int> = aqui.filter { (id, campos) ->
        val alli = enEspana[id]
        alli != null && campos.cartel != null && campos.cartel == alli.cartel && ReglaEspana.otroNombre(campos, alli.titulo)
    }.keys

    /** El cartel que va en cada una de estas películas, que son dudosas, según sus imágenes. Si TMDB falla con alguna, esa no viene. */
    private suspend fun cartelesEnVezDeEspana(region: RegionContenido, dudosas: Map<Int, CamposTmdb>): Map<Int, String> = coroutineScope {
        dudosas.map { (id, campos) ->
            async {
                val ficha = runCatching { tmdbApi.getMovieDetails(id, TMDB_API_KEY, null, "images", "es,en").body() }.getOrNull() ?: return@async null
                ReglaEspana.cartel(campos.cartel, ficha.images?.posters.conLetras(), region, otroNombre = true)?.let { id to it }
            }
        }.awaitAll().filterNotNull().toMap()
    }

    private suspend fun fetchTmdbTrailers(
        tmdbId: Int,
        tmdbType: String,
        preferredLanguage: String
    ): List<MetaTrailer> {
        val localizedResults = when (tmdbType) {
            "tv" -> runCatching {
                tmdbApi.getTvVideos(tmdbId, TMDB_API_KEY, preferredLanguage).body()?.results.orEmpty()
            }.getOrElse {
                Log.w(TAG, "Failed to fetch localized TV trailers for $tmdbId: ${it.message}")
                emptyList()
            }

            else -> runCatching {
                tmdbApi.getMovieVideos(tmdbId, TMDB_API_KEY, preferredLanguage).body()?.results.orEmpty()
            }.getOrElse {
                Log.w(TAG, "Failed to fetch localized movie trailers for $tmdbId: ${it.message}")
                emptyList()
            }
        }

        val mergedResults = if (
            localizedResults.isNotEmpty() ||
            preferredLanguage.equals(TMDB_TRAILER_FALLBACK_LANGUAGE, ignoreCase = true)
        ) {
            localizedResults
        } else {
            val fallbackResults = when (tmdbType) {
                "tv" -> runCatching {
                    tmdbApi.getTvVideos(tmdbId, TMDB_API_KEY, TMDB_TRAILER_FALLBACK_LANGUAGE)
                        .body()?.results.orEmpty()
                }.getOrElse {
                    Log.w(TAG, "Failed to fetch fallback TV trailers for $tmdbId: ${it.message}")
                    emptyList()
                }

                else -> runCatching {
                    tmdbApi.getMovieVideos(tmdbId, TMDB_API_KEY, TMDB_TRAILER_FALLBACK_LANGUAGE)
                        .body()?.results.orEmpty()
                }.getOrElse {
                    Log.w(TAG, "Failed to fetch fallback movie trailers for $tmdbId: ${it.message}")
                    emptyList()
                }
            }
            localizedResults + fallbackResults
        }

        return rankTmdbTrailers(mergedResults)
            .mapNotNull { video ->
                val ytId = video.key?.trim()?.takeIf { YOUTUBE_VIDEO_ID_REGEX.matches(it) } ?: return@mapNotNull null
                MetaTrailer(
                    source = "TMDB",
                    type = video.type?.takeIf(String::isNotBlank),
                    name = video.name?.takeIf(String::isNotBlank),
                    ytId = ytId,
                    lang = video.iso6391?.takeIf(String::isNotBlank)
                )
            }
            .distinctBy { it.ytId }
    }

    private fun rankTmdbTrailers(results: List<TmdbVideoResult>): List<TmdbVideoResult> {
        fun typePriority(type: String?): Int = when (type?.trim()?.lowercase(Locale.US)) {
            "trailer" -> 0
            "teaser" -> 1
            "clip" -> 2
            "featurette" -> 3
            else -> 4
        }

        return results
            .asSequence()
            .filter { video ->
                video.site.equals("YouTube", ignoreCase = true) &&
                    !video.key.isNullOrBlank()
            }
            .sortedWith(
                compareBy<TmdbVideoResult> { typePriority(it.type) }
                    .thenByDescending { it.official == true }
                    .thenByDescending { it.publishedAt.orEmpty() }
            )
            .toList()
    }

    suspend fun fetchEpisodeEnrichment(
        tmdbId: String,
        seasonNumbers: List<Int>,
        language: String = "en"
    ): Map<Pair<Int, Int>, TmdbEpisodeEnrichment> = withContext(ioDispatcher) {
        val normalizedLanguage = normalizeTmdbLanguage(language)
        val cacheKey = "$tmdbId:${seasonNumbers.sorted().joinToString(",")}:$normalizedLanguage"
        episodeCache[cacheKey]?.let { return@withContext it }
        episodeInFlight[cacheKey]?.let { return@withContext it.await() }

        val numericId = tmdbId.toIntOrNull() ?: return@withContext emptyMap()
        val requestDeferred = CompletableDeferred<Map<Pair<Int, Int>, TmdbEpisodeEnrichment>>()
        episodeInFlight.putIfAbsent(cacheKey, requestDeferred)?.let { existing ->
            return@withContext existing.await()
        }
        try {
            val region = RegionContenido.deIdiomaTmdb(normalizedLanguage)
            val completo = AtomicBoolean(true)
            val semaphore = Semaphore(TMDB_SEASON_REQUEST_CONCURRENCY)
            val seasonResults = coroutineScope {
                seasonNumbers.distinct().map { season ->
                    async {
                        semaphore.withPermit {
                            try {
                                val response = tmdbApi.getTvSeasonDetails(
                                    numericId,
                                    season,
                                    TMDB_API_KEY,
                                    normalizedLanguage
                                )
                                val vueltas = conVueltas(region, response.body()?.episodes.orEmpty(), { porOrden ->
                                    episodiosJuntos(porOrden).any { ReglaFalta.nombreDeEpisodio(it.name) || it.overview.isNullOrBlank() }
                                }) { idioma -> tmdbApi.getTvSeasonDetails(numericId, season, TMDB_API_KEY, idioma).body()?.episodes }
                                if (!vueltas.completo) completo.set(false)
                                episodiosJuntos(vueltas.porOrden).mapNotNull { episode ->
                                    val episodeNumber = episode.episodeNumber ?: return@mapNotNull null
                                    (season to episodeNumber) to episode.toEnrichment()
                                }.toMap()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                Log.w(TAG, "Failed to fetch TMDB season $season: ${e.message}")
                                emptyMap()
                            }
                        }
                    }
                }.awaitAll()
            }

            val finalResult = buildMap {
                seasonResults.forEach(::putAll)
            }
            if (finalResult.isNotEmpty() && completo.get()) {
                episodeCache[cacheKey] = finalResult
            }
            requestDeferred.complete(finalResult)
            finalResult
        } catch (e: CancellationException) {
            requestDeferred.cancel(e)
            throw e
        } finally {
            if (!requestDeferred.isCompleted) {
                requestDeferred.complete(emptyMap())
            }
            episodeInFlight.remove(cacheKey, requestDeferred)
        }
    }

    /**
     * BalooTV: los textos de TMDB de [episodios] (la numeración de la ficha, la de Cinemeta), casados con los
     * de TMDB aunque reparta la serie en otras temporadas (`NumeracionTmdb`). Con [temporadas] solo se piden esas temporadas
     * de la ficha. Si no se sabe cómo numera TMDB, se casa por número como antes.
     */
    suspend fun fetchEpisodeEnrichmentFicha(
        tmdbId: String,
        episodios: List<Pair<Int, Int>>,
        language: String,
        temporadas: Set<Int>? = null
    ): Map<Pair<Int, Int>, TmdbEpisodeEnrichment> {
        val recuento = recuentoTemporadas(tmdbId)
        val traduccion = if (recuento.isEmpty()) episodios.associateWith { it }
        else NumeracionTmdb.traducir(episodios, recuento) + episodios.filter { it.first == 0 }.associateWith { it }
        val pedidos = if (temporadas == null) traduccion else traduccion.filterKeys { it.first in temporadas }
        if (pedidos.isEmpty()) return emptyMap()
        val tmdb = fetchEpisodeEnrichment(tmdbId, pedidos.values.map { it.first }.distinct(), language)
        return pedidos.mapNotNull { (ficha, deTmdb) -> tmdb[deTmdb]?.let { ficha to it } }.toMap()
    }

    /** Cuántos episodios tiene cada temporada de la serie en TMDB (sin la 0); vacío si no se puede saber. */
    private suspend fun recuentoTemporadas(tmdbId: String): Map<Int, Int> = withContext(ioDispatcher) {
        recuentoCache[tmdbId]?.let { return@withContext it }
        val numericId = tmdbId.toIntOrNull() ?: return@withContext emptyMap()
        val recuento = runCatching {
            tmdbApi.getTvDetails(numericId, TMDB_API_KEY, "en-US").body()?.seasons.orEmpty()
                .mapNotNull { s -> val t = s.seasonNumber ?: return@mapNotNull null; s.episodeCount?.let { t to it } }
                .filter { it.first > 0 && it.second > 0 }.toMap()
        }.getOrElse { e ->
            if (e is CancellationException) throw e
            Log.w(TAG, "Sin recuento de temporadas de TMDB para $tmdbId: ${e.message}")
            emptyMap()
        }
        if (recuento.isNotEmpty()) recuentoCache[tmdbId] = recuento
        recuento
    }

    suspend fun fetchMoreLikeThis(
        tmdbId: String,
        contentType: ContentType,
        language: String = "en",
        maxItems: Int = 12
    ): List<MetaPreview> = withContext(ioDispatcher) {
        val normalizedLanguage = normalizeTmdbLanguage(language)
        val itemLimit = maxItems.coerceAtLeast(1)
        val cacheKey = "$tmdbId:${contentType.name}:$normalizedLanguage:more_like:$itemLimit"
        moreLikeThisCache[cacheKey]?.let { return@withContext it }

        val numericId = tmdbId.toIntOrNull() ?: return@withContext emptyList()
        val tmdbType = when (contentType) {
            ContentType.SERIES, ContentType.TV -> "tv"
            else -> "movie"
        }

        val includeImageLanguage = buildString {
            append(normalizedLanguage.substringBefore("-"))
            append(",")
            append(normalizedLanguage)
            append(",en,null")
        }

        try {
            val region = RegionContenido.deIdiomaTmdb(normalizedLanguage)
            suspend fun enOtro(idioma: String) = when (tmdbType) {
                "tv" -> tmdbApi.getTvRecommendations(numericId, TMDB_API_KEY, idioma).body()
                else -> tmdbApi.getMovieRecommendations(numericId, TMDB_API_KEY, idioma).body()
            }?.results
            // En latino, la de España hace falta siempre, para los carteles: se pide a la vez que la primera.
            val deEspana = if (region.vueltas.isEmpty()) null else async { runCatching { enOtro(RegionContenido.ESPANA) }.getOrNull() }
            suspend fun vuelta(idioma: String) = if (idioma == RegionContenido.ESPANA) deEspana?.await() else enOtro(idioma)
            val recommendations = when (tmdbType) {
                "tv" -> tmdbApi.getTvRecommendations(numericId, TMDB_API_KEY, normalizedLanguage).body()
                else -> tmdbApi.getMovieRecommendations(numericId, TMDB_API_KEY, normalizedLanguage).body()
            }

            val rawResults = recommendations?.results
                .orEmpty()
                .filter { it.id > 0 }
            val languageCode = normalizedLanguage.substringBefore("-")
            val sortedResults = rawResults
                .sortedWith(
                    compareByDescending<TmdbRecommendationResult> {
                        it.originalLanguage?.equals(languageCode, ignoreCase = true) == true
                    }
                        .thenByDescending { it.voteCount ?: 0 }
                        .thenByDescending { it.voteAverage ?: 0.0 }
                )
            val qualityFilteredResults = sortedResults.filter { rec ->
                val voteCount = rec.voteCount ?: 0
                val voteAverage = rec.voteAverage ?: 0.0
                val localized = rec.originalLanguage?.equals(languageCode, ignoreCase = true) == true
                localized || voteCount >= 20 || voteAverage >= 6.0
            }
            val elegidas = (if (qualityFilteredResults.isNotEmpty()) {
                qualityFilteredResults
            } else {
                sortedResults
            }).take(itemLimit)
            val vueltas = conVueltas(region, elegidas, { listas -> juntarPorId(listas, { it.id }, { it.campos() }).values.any(ReglaFalta::algo) }, ::vuelta)
            val juntas = if (region.vueltas.isEmpty()) emptyMap() else juntarPorId(vueltas.porOrden, { it.id }, { it.campos() })
            val recommendationResults = elegidas.map { r -> juntas[r.id]?.let { r.copy(title = it.titulo, name = null, overview = it.sinopsis, posterPath = it.cartel) } ?: r }
            val enEspana = deEspana?.await()
            val dudosos = conCartelDudoso(juntas, enEspana.orEmpty().associate { it.id to it.campos() })
            // Un fallo no se da por sabido: se enseña lo que hay y la próxima vez se vuelve a pedir.
            val completo = AtomicBoolean(vueltas.completo && (deEspana == null || enEspana != null))
            // BalooTV: el anime sin título en castellano llega en japonés; entonces, el inglés, como en el catálogo.
            val enIngles = if (region.vueltas.isNotEmpty() || recommendationResults.none { com.nuvio.tv.balootv.catalogo.TituloEspanol.esJapones(it.title ?: it.name.orEmpty()) }) {
                emptyMap()
            } else {
                runCatching {
                    when (tmdbType) {
                        "tv" -> tmdbApi.getTvRecommendations(numericId, TMDB_API_KEY, "en-US").body()
                        else -> tmdbApi.getMovieRecommendations(numericId, TMDB_API_KEY, "en-US").body()
                    }?.results.orEmpty().associate { it.id to (it.title ?: it.name) }
                }.getOrDefault(emptyMap())
            }

            val items = coroutineScope {
                recommendationResults.map { rec ->
                    async {
                        val recTmdbType = when (rec.mediaType?.trim()?.lowercase()) {
                            "tv" -> "tv"
                            "movie" -> "movie"
                            else -> tmdbType
                        }
                        val recContentType = if (recTmdbType == "tv") ContentType.SERIES else ContentType.MOVIE
                        val title = (rec.title?.takeIf { it.isNotBlank() }
                            ?: rec.name?.takeIf { it.isNotBlank() }
                            ?: rec.originalTitle?.takeIf { it.isNotBlank() }
                            ?: rec.originalName?.takeIf { it.isNotBlank() }
                            ?: return@async null)
                            .let { com.nuvio.tv.balootv.catalogo.TituloEspanol.elegir(it, enIngles[rec.id]) }

                        var posterPath = rec.posterPath
                        val backdrops = runCatching {
                            if (rec.id in dudosos) {
                                // Los carteles vienen en la misma respuesta que los fondos.
                                val images = when (recTmdbType) {
                                    "tv" -> tmdbApi.getTvFondosYCarteles(rec.id, TMDB_API_KEY, includeImageLanguage)
                                    else -> tmdbApi.getMovieFondosYCarteles(rec.id, TMDB_API_KEY, includeImageLanguage)
                                }.body()
                                if (images != null) posterPath = ReglaEspana.cartel(posterPath, images.posters.conLetras(), region, otroNombre = true)
                                images?.let { it.backdrops.orEmpty() }
                            } else when (recTmdbType) {
                                "tv" -> tmdbApi.getTvImages(rec.id, TMDB_API_KEY, includeImageLanguage)
                                else -> tmdbApi.getMovieImages(rec.id, TMDB_API_KEY, includeImageLanguage)
                            }.body()?.let { it.backdrops.orEmpty() }
                        }.getOrNull()
                        if (backdrops == null && rec.id in dudosos) completo.set(false)
                        val localizedBackdropPath = backdrops?.let { images ->
                            selectBestLocalizedImagePath(
                                images = images,
                                normalizedLanguage = normalizedLanguage
                            )
                        }

                        val backdrop = buildImageUrl(localizedBackdropPath ?: rec.backdropPath, size = "w1280")
                        val fallbackPoster = buildImageUrl(posterPath, size = "w780")

                        val releaseInfo = if (recTmdbType == "tv") {
                            val startYear = rec.firstAirDate.yearPart()
                            if (startYear != null) {
                                val tvDetails = runCatching {
                                    tmdbApi.getTvDetails(rec.id, TMDB_API_KEY, normalizedLanguage).body()
                                }.getOrNull()
                                val status = tvDetails?.status
                                val endYear = tvDetails?.lastAirDate.yearPart()
                                buildShowYearRange(startYear, endYear, status)
                            } else null
                        } else {
                            rec.releaseDate.yearPart()
                        }

                        MetaPreview(
                            id = "tmdb:${rec.id}",
                            type = recContentType,
                            name = title,
                            // BalooTV: carteles 2:3 en «Más como esta» (la imagen apaisada se recortaba).
                            poster = fallbackPoster ?: backdrop,
                            posterShape = PosterShape.POSTER,
                            background = backdrop,
                            logo = null,
                            description = rec.overview?.takeIf { it.isNotBlank() },
                            releaseInfo = releaseInfo,
                            imdbRating = rec.voteAverage?.toFloat(),
                            genres = emptyList(),
                            landscapePoster = backdrop,
                            rawPosterUrl = fallbackPoster
                        )
                    }
                }.awaitAll().filterNotNull()
            }

            if (completo.get()) moreLikeThisCache[cacheKey] = items
            items
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch recommendations for $tmdbId: ${e.message}")
            emptyList()
        }
    }

    private val collectionCache = ConcurrentHashMap<String, TmdbMovieCollection>()

    suspend fun fetchMovieCollection(
        collectionId: Int,
        language: String = "en"
    ): TmdbMovieCollection = withContext(ioDispatcher) {
        val normalizedLanguage = normalizeTmdbLanguage(language)
        val cacheKey = "$collectionId:$normalizedLanguage:collection"
        collectionCache[cacheKey]?.let { return@withContext it }

        try {
            // BalooTV: la saga del contrato C5 con una sola petición. El cartel es el poster_path de cada parte; antes
            // se pedían además las imágenes de cada una (una saga de 8 eran 9 peticiones).
            val region = RegionContenido.deIdiomaTmdb(normalizedLanguage)
            suspend fun enOtro(idioma: String) = tmdbApi.getCollectionDetails(collectionId, TMDB_API_KEY, idioma).body()?.parts
            // En latino, la de España hace falta siempre, para los carteles: se pide a la vez que la primera.
            val deEspana = if (region.vueltas.isEmpty()) null else async { runCatching { enOtro(RegionContenido.ESPANA) }.getOrNull() }
            suspend fun vuelta(idioma: String) = if (idioma == RegionContenido.ESPANA) deEspana?.await() else enOtro(idioma)
            val respuesta = tmdbApi.getCollectionDetails(collectionId, TMDB_API_KEY, normalizedLanguage).body()
            val estrenadas = Saga.partes(respuesta?.parts.orEmpty(), LocalDate.now(region.zona))
            val vueltas = conVueltas(region, estrenadas, { listas -> juntarPorId(listas, { it.id }, { it.campos() }).values.any(ReglaFalta::algo) }, ::vuelta)
            var completo = vueltas.completo
            val partes = if (region.vueltas.isEmpty()) estrenadas else {
                val juntas = juntarPorId(vueltas.porOrden, { it.id }, { it.campos() })
                val enEspana = deEspana?.await()
                val dudosos = conCartelDudoso(juntas, enEspana.orEmpty().associate { it.id to it.campos() })
                val carteles = cartelesEnVezDeEspana(region, juntas.filterKeys { it in dudosos })
                if (enEspana == null || carteles.size < dudosos.size) completo = false
                estrenadas.map { p -> juntas[p.id]?.let { p.copy(title = it.titulo, overview = it.sinopsis, posterPath = carteles[p.id] ?: it.cartel) } ?: p }
            }
            val items = partes.map { part ->
                val poster = buildImageUrl(part.posterPath, size = "w342")
                MetaPreview(
                    id = "tmdb:${part.id}",
                    type = ContentType.MOVIE,
                    name = part.title?.takeIf { it.isNotBlank() } ?: part.originalTitle.orEmpty(),
                    poster = poster,
                    posterShape = PosterShape.POSTER,
                    background = buildImageUrl(part.backdropPath, size = "w1280"),
                    logo = null,
                    description = part.overview?.takeIf { it.isNotBlank() },
                    releaseInfo = part.releaseDate?.take(4),
                    imdbRating = part.voteAverage?.toFloat(),
                    genres = emptyList(),
                    rawPosterUrl = poster
                )
            }
            val collection = TmdbMovieCollection(name = respuesta?.name, items = items)
            if (completo) collectionCache[cacheKey] = collection
            collection
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch collection for $collectionId: ${e.message}")
            TmdbMovieCollection(name = null, items = emptyList())
        }
    }

    suspend fun fetchEntityBrowse(
        entityKind: TmdbEntityKind,
        entityId: Int,
        sourceType: String,
        fallbackName: String? = null,
        language: String = "en"
    ): TmdbEntityBrowseData? = withContext(ioDispatcher) {
        val normalizedLanguage = normalizeTmdbLanguage(language)
        val normalizedSourceType = normalizeEntitySourceType(sourceType)
        val cacheKey = "${entityKind.routeValue}:$entityId:$normalizedSourceType:$normalizedLanguage"
        entityBrowseCache[cacheKey]?.let { return@withContext it }

        val header = fetchEntityHeader(
            entityKind = entityKind,
            entityId = entityId,
            fallbackName = fallbackName,
            language = normalizedLanguage
        )

        val rails = buildEntityMediaOrder(entityKind, normalizedSourceType)
            .flatMap { mediaType ->
                TmdbEntityRailType.values().mapNotNull { railType ->
                    val pageResult = fetchEntityRailPage(
                        entityKind = entityKind,
                        entityId = entityId,
                        mediaType = mediaType,
                        railType = railType,
                        language = normalizedLanguage,
                        page = 1
                    )
                    val items = pageResult.items
                    if (items.isEmpty()) {
                        null
                    } else {
                        TmdbEntityRail(
                            mediaType = mediaType,
                            railType = railType,
                            items = items,
                            currentPage = 1,
                            hasMore = pageResult.hasMore,
                            isLoading = false
                        )
                    }
                }
            }

        if (header == null && rails.isEmpty()) return@withContext null

        val data = TmdbEntityBrowseData(
            header = header ?: TmdbEntityHeader(
                id = entityId,
                kind = entityKind,
                name = fallbackName?.takeIf { it.isNotBlank() } ?: "Unknown",
                logo = null,
                originCountry = null,
                secondaryLabel = null,
                description = null
            ),
            rails = rails
        )
        entityBrowseCache[cacheKey] = data
        data
    }

    private suspend fun fetchEntityHeader(
        entityKind: TmdbEntityKind,
        entityId: Int,
        fallbackName: String?,
        language: String
    ): TmdbEntityHeader? {
        val cacheKey = "${entityKind.routeValue}:$entityId:$language:header"
        entityHeaderCache[cacheKey]?.let { return it }

        val header = try {
            when (entityKind) {
                TmdbEntityKind.COMPANY -> {
                    val body = tmdbApi.getCompanyDetails(entityId, TMDB_API_KEY).body()
                    if (body == null) {
                        null
                    } else {
                        TmdbEntityHeader(
                            id = body.id,
                            kind = entityKind,
                            name = body.name?.takeIf { it.isNotBlank() }
                                ?: fallbackName?.takeIf { it.isNotBlank() }
                                ?: "Unknown",
                            logo = buildImageUrl(body.logoPath, size = "w500"),
                            originCountry = body.originCountry?.takeIf { it.isNotBlank() },
                            secondaryLabel = body.headquarters?.takeIf { it.isNotBlank() },
                            description = body.description?.takeIf { it.isNotBlank() }
                        )
                    }
                }

                TmdbEntityKind.NETWORK -> {
                    val body = tmdbApi.getNetworkDetails(entityId, TMDB_API_KEY).body()
                    if (body == null) {
                        null
                    } else {
                        TmdbEntityHeader(
                            id = body.id,
                            kind = entityKind,
                            name = body.name?.takeIf { it.isNotBlank() }
                                ?: fallbackName?.takeIf { it.isNotBlank() }
                                ?: "Unknown",
                            logo = buildImageUrl(body.logoPath, size = "w500"),
                            originCountry = body.originCountry?.takeIf { it.isNotBlank() },
                            secondaryLabel = body.headquarters?.takeIf { it.isNotBlank() },
                            description = null
                        )
                    }
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "Failed to fetch ${entityKind.routeValue} header for $entityId: ${e.message}")
            null
        } ?: fallbackName?.takeIf { it.isNotBlank() }?.let {
            TmdbEntityHeader(
                id = entityId,
                kind = entityKind,
                name = it,
                logo = null,
                originCountry = null,
                secondaryLabel = null,
                description = null
            )
        }

        if (header != null) {
            entityHeaderCache[cacheKey] = header
        }
        return header
    }

    suspend fun fetchEntityRailPage(
        entityKind: TmdbEntityKind,
        entityId: Int,
        mediaType: TmdbEntityMediaType,
        railType: TmdbEntityRailType,
        language: String,
        page: Int
    ): TmdbEntityRailPageResult {
        if (entityKind == TmdbEntityKind.NETWORK && mediaType == TmdbEntityMediaType.MOVIE) {
            return TmdbEntityRailPageResult(items = emptyList(), hasMore = false)
        }

        val cacheKey = "${entityKind.routeValue}:$entityId:${mediaType.value}:${railType.value}:$language:page:$page"
        entityRailCache[cacheKey]?.let { cached ->
            return TmdbEntityRailPageResult(
                items = cached,
                hasMore = cached.isNotEmpty()
            )
        }

        val today = LocalDate.now().toString()
        val voteCountFloor = if (railType == TmdbEntityRailType.TOP_RATED) TOP_RATED_VOTE_COUNT_FLOOR else null
        val result = try {
            suspend fun loadDiscover(requestLanguage: String) = when (mediaType) {
                TmdbEntityMediaType.MOVIE -> {
                    tmdbApi.discoverMovies(
                        apiKey = TMDB_API_KEY,
                        language = requestLanguage,
                        page = page,
                        sortBy = movieSortBy(railType),
                        withCompanies = entityId.toString(),
                        releaseDateLte = if (railType == TmdbEntityRailType.RECENT) today else null,
                        voteCountGte = voteCountFloor
                    ).body()
                }

                TmdbEntityMediaType.TV -> {
                    tmdbApi.discoverTv(
                        apiKey = TMDB_API_KEY,
                        language = requestLanguage,
                        page = page,
                        sortBy = tvSortBy(railType),
                        withCompanies = if (entityKind == TmdbEntityKind.COMPANY) entityId.toString() else null,
                        withNetworks = if (entityKind == TmdbEntityKind.NETWORK) entityId.toString() else null,
                        firstAirDateLte = if (railType == TmdbEntityRailType.RECENT || entityKind == TmdbEntityKind.NETWORK) today else null,
                        voteCountGte = voteCountFloor,
                        withStatus = if (entityKind == TmdbEntityKind.NETWORK) "0|3|4" else null
                    ).body()
                }
            }

            val response = loadDiscover(language)
            val results = response?.results.orEmpty()
            val totalPages = response?.totalPages ?: page

            val isCjkLanguage = language.startsWith("ja") ||
                language.startsWith("ko") ||
                language.startsWith("zh")
            val englishTitlesById = if (
                language != "en" &&
                !isCjkLanguage &&
                discoverResultsContainCjkTitles(results)
            ) {
                englishDiscoverTitlesById(loadDiscover("en")?.results.orEmpty())
            } else {
                emptyMap()
            }

            val mappedItems = results
                .filter { it.id > 0 }
                .mapNotNull { discoverItem ->
                    mapEntityDiscoverResult(
                        result = discoverItem,
                        mediaType = mediaType,
                        preferredLanguage = language,
                        englishTitlesById = englishTitlesById
                    )
                }
                .take(ENTITY_RAIL_MAX_ITEMS)

            TmdbEntityRailPageResult(
                items = mappedItems,
                hasMore = page < totalPages && mappedItems.isNotEmpty()
            )
        } catch (e: Exception) {
            Log.w(
                TAG,
                "Failed to fetch ${entityKind.routeValue} rail ${railType.value}/${mediaType.value} for $entityId: ${e.message}"
            )
            TmdbEntityRailPageResult(items = emptyList(), hasMore = false)
        }

        if (result.items.isNotEmpty()) {
            entityRailCache[cacheKey] = result.items
        }
        return result
    }

    private fun mapEntityDiscoverResult(
        result: TmdbDiscoverResult,
        mediaType: TmdbEntityMediaType,
        preferredLanguage: String,
        englishTitlesById: Map<Int, String>
    ): MetaPreview? {
        val title = resolveDisplayLabel(
            localized = result.title ?: result.name,
            original = result.originalTitle ?: result.originalName,
            fallbackEnglish = englishTitlesById[result.id],
            preferredLanguage = preferredLanguage
        ) ?: return null

        val poster = buildImageUrl(result.posterPath, size = "w500")
            ?: buildImageUrl(result.backdropPath, size = "w780")
            ?: return null
        val background = buildImageUrl(result.backdropPath, size = "w1280")
        val releaseInfo = when (mediaType) {
            TmdbEntityMediaType.MOVIE -> result.releaseDate?.take(4)
            TmdbEntityMediaType.TV -> result.firstAirDate?.take(4)
        }

        return MetaPreview(
            id = "tmdb:${result.id}",
            type = if (mediaType == TmdbEntityMediaType.TV) ContentType.SERIES else ContentType.MOVIE,
            name = title,
            poster = poster,
            posterShape = PosterShape.POSTER,
            background = background,
            logo = null,
            description = result.overview?.takeIf { it.isNotBlank() },
            releaseInfo = releaseInfo,
            imdbRating = result.voteAverage?.toFloat(),
            genres = emptyList()
        )
    }

    internal fun buildEntityMediaOrder(
        entityKind: TmdbEntityKind,
        sourceType: String
    ): List<TmdbEntityMediaType> {
        if (entityKind == TmdbEntityKind.NETWORK) {
            return listOf(TmdbEntityMediaType.TV)
        }

        return when (normalizeEntitySourceType(sourceType)) {
            "movie" -> listOf(TmdbEntityMediaType.MOVIE, TmdbEntityMediaType.TV)
            else -> listOf(TmdbEntityMediaType.TV, TmdbEntityMediaType.MOVIE)
        }
    }

    private fun normalizeEntitySourceType(sourceType: String): String {
        return when (sourceType.trim().lowercase(Locale.US)) {
            "movie" -> "movie"
            "tv", "series", "show" -> "tv"
            else -> "tv"
        }
    }

    private fun movieSortBy(railType: TmdbEntityRailType): String = when (railType) {
        TmdbEntityRailType.POPULAR -> "popularity.desc"
        TmdbEntityRailType.TOP_RATED -> "vote_average.desc"
        TmdbEntityRailType.RECENT -> "primary_release_date.desc"
    }

    private fun tvSortBy(railType: TmdbEntityRailType): String = when (railType) {
        TmdbEntityRailType.POPULAR -> "popularity.desc"
        TmdbEntityRailType.TOP_RATED -> "vote_average.desc"
        TmdbEntityRailType.RECENT -> "first_air_date.desc"
    }

    private fun buildShowYearRange(startYear: String, endYear: String?, status: String?): String {
        val isEnded = status != null && status != "Returning Series" && status != "In Production"
        return when {
            isEnded && endYear != null && endYear != startYear -> "$startYear-$endYear"
            isEnded -> startYear
            else -> "$startYear-"
        }
    }

    private fun String?.yearPart(): String? {
        val value = this?.trim()?.takeIf { it.length >= 4 }?.take(4) ?: return null
        return value.takeIf { it.all(Char::isDigit) }
    }

    private fun buildImageUrl(path: String?, size: String): String? {
        val clean = path?.trim()?.takeIf { it.isNotBlank() } ?: return null
        return "https://image.tmdb.org/t/p/$size$clean"
    }

    private fun normalizeTmdbLanguage(language: String?): String {
        val raw = language
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?.replace('_', '-')
            ?: return "en"
        // Normalize region code to uppercase (e.g. pt-br -> pt-BR)
        val normalized = raw.split("-").let { parts ->
            if (parts.size == 2) "${parts[0].lowercase(Locale.US)}-${parts[1].uppercase(Locale.US)}"
            else raw.lowercase(Locale.US)
        }
        // Map codes unsupported by TMDB to their closest equivalent
        return when (normalized) {
            "es-419" -> "es-MX"
            else -> normalized
        }
    }

    private fun selectBestLocalizedImagePath(
        images: List<TmdbImage>,
        normalizedLanguage: String,
        /** En latino, si el título se llama de otra manera en España: sus imágenes no cuentan. */
        otroNombre: Boolean = false
    ): String? {
        if (images.isEmpty()) return null
        val region = RegionContenido.deIdiomaTmdb(normalizedLanguage)
        if (region.vueltas.isNotEmpty()) return ReglaEspana.mejor(images.conLetras(), region, otroNombre)
        val languageCode = normalizedLanguage.substringBefore("-")
        val explicitRegion = normalizedLanguage.substringAfter("-", "").uppercase(Locale.US).takeIf { it.length == 2 }
        val regionCode = explicitRegion
            ?: LANGUAGE_DEFAULT_REGION[languageCode]
            ?: DEFAULT_LANGUAGE_REGIONS[languageCode]
        // Once we have any region (explicit like fr-FR, or inferred for a bare "fr" via
        // the default-region map), prefer the exact region match first, then same-language
        // with no region, then same-language from any other region (cross-region fallback
        // e.g. pt-PT for pt-BR), and only then fall back to English.
        return images
            .sortedWith(
                compareByDescending<TmdbImage> { it.iso6391 == languageCode && it.iso31661 == regionCode }
                    .thenByDescending { it.iso6391 == languageCode && it.iso31661 == null }
                    .thenByDescending { it.iso6391 == languageCode }
                    .thenByDescending { it.iso6391 == "en" }
                    .thenByDescending { it.iso6391 == null }
            )
            .firstOrNull()
            ?.filePath
    }

    companion object {
        private val DEFAULT_LANGUAGE_REGIONS = mapOf(
            "pt" to "PT",
            "es" to "ES"
        )
        private const val ENTITY_RAIL_MAX_ITEMS = 20
        private const val TOP_RATED_VOTE_COUNT_FLOOR = 200
    }

}

private fun List<TmdbImage>?.conLetras() = orEmpty().map { ImagenConLetras(it.filePath, it.iso6391, it.iso31661) }

private fun TmdbDetailsResponse.campos() = CamposTmdb(legible(title ?: name), originalTitle ?: originalName, originalLanguage, overview, posterPath)

/** Con la ficha en el idioma del país y sus traducciones. */
private fun TmdbDetailsResponse.otroNombreEnEspana(): Boolean =
    ReglaEspana.otroNombre(campos(), translations?.translations.orEmpty().firstOrNull { it.iso6391 == "es" && it.iso31661 == "ES" }?.data?.let { it.title ?: it.name })

private fun TmdbRecommendationResult.campos() =
    CamposTmdb(legible(title ?: name), originalTitle ?: originalName, originalLanguage, overview, posterPath)

private fun TmdbCollectionPart.campos() = CamposTmdb(legible(title), originalTitle, originalLanguage, overview, posterPath)

private fun fichaJunta(porOrden: List<TmdbDetailsResponse>): CamposTmdb? = ReglaFalta.juntar(
    porOrden.map { it.campos() }
)

/** Los episodios de la primera lista. El nombre y la sinopsis que falten salen de las demás; lo otro no cambia con el idioma. */
private fun episodiosJuntos(listas: List<List<TmdbEpisode>>): List<TmdbEpisode> {
    if (listas.size == 1) return listas.first()
    val porNumero = listas.map { lista -> lista.associateBy { it.episodeNumber } }
    return listas.first().map { episodio ->
        val iguales = porNumero.mapNotNull { it[episodio.episodeNumber] }
        episodio.copy(
            name = iguales.firstOrNull { !ReglaFalta.nombreDeEpisodio(it.name) }?.name ?: episodio.name,
            overview = iguales.firstNotNullOfOrNull { e -> e.overview?.takeIf { it.isNotBlank() } }
        )
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)

private data class Quintuple<A, B, C, D, E>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
    val fifth: E
)

// Fallback regions for language codes that don't carry a region tag (e.g. "fr"
// instead of "fr-FR"). Without this, non-hyphenated locales fall straight through
// to the US/GB defaults in preferredRegions and users see American ratings.
private val LANGUAGE_DEFAULT_REGION: Map<String, String> = mapOf(
    "ar" to "SA", "bg" to "BG", "bs" to "BA", "cs" to "CZ", "da" to "DK",
    "de" to "DE", "el" to "GR", "es" to "ES", "et" to "EE", "fi" to "FI",
    "fr" to "FR", "he" to "IL", "hi" to "IN", "hr" to "HR", "hu" to "HU",
    "id" to "ID", "it" to "IT", "ja" to "JP", "ko" to "KR", "lt" to "LT",
    "lv" to "LV", "nl" to "NL", "no" to "NO", "pl" to "PL", "pt" to "PT",
    "ro" to "RO", "ru" to "RU", "sk" to "SK", "sl" to "SI", "sr" to "RS",
    "sv" to "SE", "th" to "TH", "tr" to "TR", "uk" to "UA", "vi" to "VN",
    "zh" to "CN"
)

private fun preferredRegions(normalizedLanguage: String): List<String> {
    val languageCode = normalizedLanguage.substringBefore("-").lowercase(Locale.US)
    val fromLanguage = normalizedLanguage.substringAfter("-", "").uppercase(Locale.US).takeIf { it.length == 2 }
        ?: LANGUAGE_DEFAULT_REGION[languageCode]
    return buildList {
        if (!fromLanguage.isNullOrBlank()) add(fromLanguage)
        // En latino, detrás de la de México, las del castellano.
        if (RegionContenido.deIdiomaTmdb(normalizedLanguage).vueltas.isNotEmpty()) add("ES")
        add("US")
        add("GB")
    }.distinct()
}

private fun selectMovieAgeRating(
    countries: List<com.nuvio.tv.data.remote.api.TmdbMovieReleaseDateCountry>,
    normalizedLanguage: String
): String? {
    val preferred = preferredRegions(normalizedLanguage)
    val byRegion = countries.associateBy { it.iso31661?.uppercase(Locale.US) }
    preferred.forEach { region ->
        val rating = byRegion[region]
            ?.releaseDates
            .orEmpty()
            .mapNotNull { it.certification?.trim() }
            .firstOrNull { it.isNotBlank() }
        if (!rating.isNullOrBlank()) return rating
    }
    return countries
        .asSequence()
        .flatMap { it.releaseDates.orEmpty().asSequence() }
        .mapNotNull { it.certification?.trim() }
        .firstOrNull { it.isNotBlank() }
}

private fun selectTvAgeRating(
    ratings: List<com.nuvio.tv.data.remote.api.TmdbTvContentRatingItem>,
    normalizedLanguage: String
): String? {
    val preferred = preferredRegions(normalizedLanguage)
    val byRegion = ratings.associateBy { it.iso31661?.uppercase(Locale.US) }
    preferred.forEach { region ->
        val rating = byRegion[region]?.rating?.trim()
        if (!rating.isNullOrBlank()) return rating
    }
    return ratings
        .mapNotNull { it.rating?.trim() }
        .firstOrNull { it.isNotBlank() }
}

data class TmdbMovieCollection(
    val name: String?,
    val items: List<MetaPreview>
)

data class TmdbEnrichment(
    val localizedTitle: String?,
    val description: String?,
    val genres: List<String>,
    val backdrop: String?,
    val logo: String?,
    val poster: String?,
    val releaseInfo: String?,
    val rating: Double?,
    val runtimeMinutes: Int?,
    val productionCompanies: List<MetaCompany>,
    val networks: List<MetaCompany>,
    val ageRating: String?,
    val status: String?,
    val countries: List<String>?,
    val language: String?,
    val collectionId: Int?,
    val collectionName: String?,
    val originalTitle: String? = null,
    val alternativeTitles: List<String> = emptyList(),
    val trailers: List<MetaTrailer> = emptyList(),
    val escenaCreditos: EscenaCreditos? = null
)

data class TmdbEpisodeEnrichment(
    val title: String?,
    val overview: String?,
    val thumbnail: String?,
    val airDate: String?,
    val runtimeMinutes: Int?
)

enum class TmdbEntityKind(val routeValue: String) {
    COMPANY("company"),
    NETWORK("network");

    companion object {
        fun fromRouteValue(value: String): TmdbEntityKind = when (value.trim().lowercase(Locale.US)) {
            "network" -> NETWORK
            else -> COMPANY
        }
    }
}

enum class TmdbEntityMediaType(val value: String) {
    MOVIE("movie"),
    TV("tv")
}

enum class TmdbEntityRailType(val value: String) {
    POPULAR("popular"),
    TOP_RATED("top_rated"),
    RECENT("recent")
}

data class TmdbEntityHeader(
    val id: Int,
    val kind: TmdbEntityKind,
    val name: String,
    val logo: String?,
    val originCountry: String?,
    val secondaryLabel: String?,
    val description: String?
)

data class TmdbEntityRail(
    val mediaType: TmdbEntityMediaType,
    val railType: TmdbEntityRailType,
    val items: List<MetaPreview>,
    val currentPage: Int = 1,
    val hasMore: Boolean = false,
    val isLoading: Boolean = false
)

data class TmdbEntityBrowseData(
    val header: TmdbEntityHeader,
    val rails: List<TmdbEntityRail>
)

data class TmdbEntityRailPageResult(
    val items: List<MetaPreview>,
    val hasMore: Boolean
)

private fun TmdbEpisode.toEnrichment(): TmdbEpisodeEnrichment {
    val title = name?.takeIf { it.isNotBlank() }
    val overview = overview?.takeIf { it.isNotBlank() }
    val thumbnail = stillPath?.takeIf { it.isNotBlank() }?.let { "https://image.tmdb.org/t/p/w500$it" }
    val airDate = airDate?.takeIf { it.isNotBlank() }
    return TmdbEpisodeEnrichment(
        title = title,
        overview = overview,
        thumbnail = thumbnail,
        airDate = airDate,
        runtimeMinutes = runtime
    )
}

private fun discoverResultsContainCjkTitles(results: List<TmdbDiscoverResult>): Boolean {
    return results.any { result ->
        containsCjkOrHangul(result.title ?: result.name ?: return@any false)
    }
}

private fun englishDiscoverTitlesById(results: List<TmdbDiscoverResult>): Map<Int, String> {
    val titles = LinkedHashMap<Int, String>()
    results.forEach { result ->
        val text = result.title?.trim()?.takeIf { it.isNotBlank() }
            ?: result.name?.trim()?.takeIf { it.isNotBlank() }
            ?: return@forEach
        if (!containsCjkOrHangul(text)) {
            titles.putIfAbsent(result.id, text)
        }
    }
    return titles
}

internal fun containsCjkOrHangul(text: String): Boolean {
    return text.any { ch ->
        ch in '\u3040'..'\u30FF' ||  // Hiragana + Katakana
        ch in '\u4E00'..'\u9FFF' ||  // CJK Unified Ideographs
        ch in '\u3400'..'\u4DBF' ||  // CJK Extension A
        ch in '\uAC00'..'\uD7AF' ||  // Hangul Syllables
        ch in '\u1100'..'\u11FF' ||  // Hangul Jamo
        ch in '\u3130'..'\u318F'     // Hangul Compatibility Jamo
    }
}

internal fun resolveDisplayLabel(
    localized: String?,
    original: String?,
    fallbackEnglish: String? = null,
    preferredLanguage: String
): String? {
    val name = localized?.trim()?.takeIf { it.isNotBlank() }
    val originalLabel = original?.trim()?.takeIf { it.isNotBlank() }
    val fallback = fallbackEnglish?.trim()?.takeIf { it.isNotBlank() }

    if (name == null) return originalLabel ?: fallback
    val lang = preferredLanguage.lowercase(Locale.US)

    // User explicitly prefers CJK / Hangul
    if (lang.startsWith("ja") || lang.startsWith("ko") || lang.startsWith("zh")) {
        return name
    }

    // If already Latin or non-CJK script, keep localized label
    if (!containsCjkOrHangul(name)) {
        return name
    }

    // Label is CJK/Hangul: if original is Latin (Romaji/stage name), use it
    if (originalLabel != null && !containsCjkOrHangul(originalLabel)) {
        return originalLabel
    }

    // If English fallback exists and is Latin / non-CJK, prefer it
    if (fallback != null && !containsCjkOrHangul(fallback)) {
        return fallback
    }

    // Otherwise fallback to whatever non-null exists
    return fallback ?: originalLabel ?: name
}
