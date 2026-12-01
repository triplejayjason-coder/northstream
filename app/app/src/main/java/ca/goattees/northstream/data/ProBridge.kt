package ca.goattees.northstream.data

import android.content.Context
import ca.goattees.northstream.proapi.FreeProProvider
import ca.goattees.northstream.proapi.ProProvider
import ca.goattees.northstream.proapi.SyncLocalData

/**
 * Premium bridge (v0.8.0, open-core).
 *
 * The app never imports the private `:pro` module directly. This
 * object loads it by reflection when it is on the classpath (release
 * builds made with the northstream-pro repo cloned into app/pro) and
 * falls back to [FreeProProvider] otherwise (every public checkout).
 * R8/minification is off in this project, so the implementation class
 * name survives the build; the reflective load is the whole point of
 * the split — the public repo compiles and runs with no Pro code at
 * all.
 *
 * The app calls [current] for licence/sync work and checks [hasPro]
 * before showing any Premium UI. Nothing already free ever asks this
 * bridge for permission.
 */
object ProBridge {

    private var provider: ProProvider = FreeProProvider()
    private var initialized = false

    /** True only when the real Pro module is on the classpath. */
    val hasPro: Boolean get() = provider.isProBuild

    /** The active provider (real or free fallback). */
    val current: ProProvider get() = provider

    /**
     * Load the Pro implementation once. Call from the activity's
     * onCreate, before any Premium UI or sync work. Safe to call
     * again — later calls are ignored.
     */
    fun init(context: Context, localData: SyncLocalData) {
        if (initialized) return
        initialized = true
        provider = try {
            val cls = Class.forName("ca.goattees.northstream.pro.ProProviderImpl")
            val ctor = cls.getDeclaredConstructor(
                Context::class.java, SyncLocalData::class.java
            )
            ctor.isAccessible = true
            ctor.newInstance(context.applicationContext, localData) as ProProvider
        } catch (e: Exception) {
            // No Pro module on the classpath: the free build. Never
            // crash, never log the exception detail (it can contain
            // class paths, not secrets, but there is nothing to act on).
            FreeProProvider()
        }
    }

    /** Cached answer: is Pro currently enabled? Never blocks on network. */
    fun isLicensed(): Boolean = provider.isLicensed()

    /** Debounced upload of local changes (no-op when unlicensed). */
    fun requestSync() = provider.requestSync()
}
