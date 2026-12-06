package app.veyl.ui

import android.content.Context
import android.content.res.Resources

/**
 * Text in the language the user chose. Set from the activity on every start, so a language change (which recreates
 * the activity) is picked up everywhere, also in plain helpers that are not composables.
 */
object L {
    @Volatile private var res: Resources? = null
    fun init(ctx: Context) { res = ctx.resources }
    fun s(id: Int, vararg args: Any): String = res!!.getString(id, *args)
    fun p(id: Int, n: Int, vararg args: Any): String = res!!.getQuantityString(id, n, *args)
}
