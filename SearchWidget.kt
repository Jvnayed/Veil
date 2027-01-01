package app.veil
import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.widget.RemoteViews

class SearchWidget : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) {
        val open = PendingIntent.getActivity(c, 0, Intent(c, Main::class.java).putExtra("focus", true), PendingIntent.FLAG_IMMUTABLE)
        val v = RemoteViews(c.packageName, R.layout.widget).apply { setOnClickPendingIntent(R.id.search, open) }
        m.updateAppWidget(ids, v)
    }
}
