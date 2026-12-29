package tech.gomeslab.lembrou.feature.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import tech.gomeslab.lembrou.core.di.work

/** Colocado na tela, mudou de tamanho ou a tela inicial pediu: a rodada de avisos redesenha no fim. */
class WidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = work(context) { alerts().sync() }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = work(context) { alerts().sync() }
}
