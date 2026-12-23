package app.badgecheck.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.ArrayRes
import app.badgecheck.R
import app.badgecheck.domain.MascotColor
import app.badgecheck.domain.MascotLook
import app.badgecheck.domain.MascotMark

/** The theme whose colours tint the art. */
internal val MascotColor.style: Int
    get() = when (this) {
        MascotColor.VIOLET -> R.style.Mascot_Violet
        MascotColor.BLUE -> R.style.Mascot_Blue
        MascotColor.TEAL -> R.style.Mascot_Teal
        MascotColor.MINT -> R.style.Mascot_Mint
        MascotColor.OLIVE -> R.style.Mascot_Olive
        MascotColor.CREAM -> R.style.Mascot_Cream
        MascotColor.APRICOT -> R.style.Mascot_Apricot
        MascotColor.TERRACOTTA -> R.style.Mascot_Terracotta
        MascotColor.COCOA -> R.style.Mascot_Cocoa
        MascotColor.TAUPE -> R.style.Mascot_Taupe
    }

private val MascotColor.layout: Int
    get() = when (this) {
        MascotColor.VIOLET -> R.layout.mascot_coat_violet
        MascotColor.BLUE -> R.layout.mascot_coat_blue
        MascotColor.TEAL -> R.layout.mascot_coat_teal
        MascotColor.MINT -> R.layout.mascot_coat_mint
        MascotColor.OLIVE -> R.layout.mascot_coat_olive
        MascotColor.CREAM -> R.layout.mascot_coat_cream
        MascotColor.APRICOT -> R.layout.mascot_coat_apricot
        MascotColor.TERRACOTTA -> R.layout.mascot_coat_terracotta
        MascotColor.COCOA -> R.layout.mascot_coat_cocoa
        MascotColor.TAUPE -> R.layout.mascot_coat_taupe
    }

/** The version of the art with this marking, from one of the arrays of values/mascot.xml. */
internal fun MascotMark.pick(context: Context, @ArrayRes versions: Int): Int =
    context.resources.obtainTypedArray(versions).use { it.getResourceId(ordinal, 0) }

/** The mascot for a widget: [art] is an array of layouts if [animated], of drawables otherwise. */
internal fun mascotViews(context: Context, look: MascotLook, @ArrayRes art: Int, animated: Boolean): RemoteViews {
    val shown = look.mark.pick(context, art)
    val coat = RemoteViews(context.packageName, look.color.layout)
    if (animated) {
        // The stub only opens once: Fresh, in BadgeWidget.kt, starts from a new one whenever the art changes.
        coat.setInt(R.id.mascot_animated, "setLayoutResource", shown)
        coat.setViewVisibility(R.id.mascot_animated, View.VISIBLE)
    } else {
        coat.setImageViewResource(R.id.mascot_still, shown)
    }
    return coat
}
