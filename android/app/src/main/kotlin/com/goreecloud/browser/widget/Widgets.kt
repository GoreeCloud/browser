package com.goreecloud.browser.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.goreecloud.browser.MainActivity
import com.goreecloud.browser.R
import com.goreecloud.browser.core.Trail
import com.goreecloud.browser.data.Seal
import com.goreecloud.browser.data.Settings
import com.goreecloud.browser.data.Shelf
import com.goreecloud.browser.ui.count
import java.io.File
import java.util.Calendar

private fun go(context: Context, action: String): PendingIntent = PendingIntent.getActivity(
    context, action.hashCode(), Intent(context, MainActivity::class.java).setAction(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
)

/** A search field for the home screen, with a private one beside it. */
class SearchWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_search)
        views.setOnClickPendingIntent(R.id.search, go(context, MainActivity.SEARCH))
        views.setOnClickPendingIntent(R.id.private_tab, go(context, MainActivity.PRIVATE))
        manager.updateAppWidget(ids, views)
    }
}

/** The last stop on today's trail. Page names stay hidden until someone allows them. */
class TrailWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = Widgets.refresh(context, null)
}

object Widgets {
    fun refresh(context: Context, open: Shelf?) {
        val manager = AppWidgetManager.getInstance(context) ?: return
        val me = ComponentName(context, TrailWidget::class.java)
        if (manager.getAppWidgetIds(me).isEmpty()) return
        val names = Settings(context).widgetNames
        val today = if (!names) emptyList() else runCatching {
            val shelf = open ?: Shelf(File(context.noBackupFilesDir, "shelf"), Seal.load(context))
            shelf.text("visits")?.let(Trail::read)?.let { Trail.today(it, System.currentTimeMillis()) }
        }.getOrNull().orEmpty()
        val views = RemoteViews(context.packageName, R.layout.widget_trail)
        views.setTextViewText(R.id.stop, if (!names) "Your trail is hidden" else today.firstOrNull()?.title ?: "Your trail starts here")
        views.setTextViewText(R.id.more, when { !names -> "Allow page names in Settings"; today.isEmpty() -> "Open a page and it becomes a stop"; today.size == 1 -> "The only stop today"; else -> "${count(today.size - 1, "more stop")} today" })
        views.setOnClickPendingIntent(R.id.trail, go(context, MainActivity.CONTINUE))
        views.setOnClickPendingIntent(R.id.rewind, go(context, MainActivity.REWIND))
        manager.updateAppWidget(me, views)
        if (names) atMidnight(context)
    }

    /** The trail clears at midnight, on the widget too. */
    private fun atMidnight(context: Context) {
        val midnight = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 5) }.timeInMillis
        val again = PendingIntent.getBroadcast(context, 0, Intent(context, TrailWidget::class.java).setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, intArrayOf(0)), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        context.getSystemService(AlarmManager::class.java)?.setWindow(AlarmManager.RTC, midnight, 10 * 60_000L, again)
    }
}
