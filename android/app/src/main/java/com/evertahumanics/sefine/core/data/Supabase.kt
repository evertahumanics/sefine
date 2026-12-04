package com.evertahumanics.sefine.core.data

import com.evertahumanics.sefine.BuildConfig
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.functions.Functions
import io.github.jan.supabase.postgrest.Postgrest
import io.github.jan.supabase.serializer.KotlinXSerializer
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json

/**
 * Single client for the whole app, talking to the same Supabase project the web
 * app uses. All business rules live in Postgres RPCs + RLS, so the app only has
 * to call them — no server of our own in between.
 *
 * The publishable key ships in the binary by design (same as the browser build);
 * every table is guarded by row-level security.
 */
object Supabase {
    val client: SupabaseClient by lazy { create() }

    /**
     * Shared JSON config. Exposed because some Postgres RPCs return a bare
     * object that is easier to decode explicitly than through `decodeSingle`.
     */
    val json: Json = Json { ignoreUnknownKeys = true }

    private fun create(): SupabaseClient {
        require(BuildConfig.SUPABASE_URL.isNotBlank()) {
            "SUPABASE_URL is missing — add it to android/secrets.properties"
        }
        require(BuildConfig.SUPABASE_ANON_KEY.isNotBlank()) {
            "SUPABASE_ANON_KEY is missing — add it to android/secrets.properties"
        }

        return createSupabaseClient(
            supabaseUrl = BuildConfig.SUPABASE_URL,
            supabaseKey = BuildConfig.SUPABASE_ANON_KEY,
        ) {
            // The `ai-chat` edge function waits on a model reply, which routinely
            // exceeds the defaults. Two separate clocks have to be raised:
            // supabase-kt's own request timeout (10s by default ~= an infinite
            // loop guard) and OkHttp's socket read timeout, which ktor does not
            // touch and which fires first at its own 10s default.
            requestTimeout = 90.seconds
            httpEngine = OkHttp.create {
                config {
                    readTimeout(90, TimeUnit.SECONDS)
                    writeTimeout(90, TimeUnit.SECONDS)
                    connectTimeout(30, TimeUnit.SECONDS)
                }
            }

            // supabase-kt already defaults to ignoreUnknownKeys; rebuilding the
            // Json here would drop that, so it is set explicitly.
            install(Postgrest) { serializer = KotlinXSerializer(json) }
            install(Auth)
            install(Functions)
        }
    }
}
