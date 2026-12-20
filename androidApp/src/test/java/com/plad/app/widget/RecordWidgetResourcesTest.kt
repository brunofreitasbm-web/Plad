package com.plad.app.widget

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.plad.app.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** Recursos do ícone e do widget só com ícone (sem o texto fixo "Gravar" no botão). */
@RunWith(RobolectricTestRunner::class)
class RecordWidgetResourcesTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()

    @Test fun descricaoDoWidgetEhGravar() {
        assertEquals("Gravar", ctx.getString(R.string.plad_widget_record_description))
    }

    @Test fun iconesExistemEInflam() {
        listOf(R.drawable.ic_widget_record, R.drawable.ic_stat_plad, R.drawable.ic_launcher_foreground,
            R.drawable.ic_launcher_monochrome, R.drawable.ic_launcher_background, R.mipmap.ic_launcher, R.mipmap.ic_launcher_round)
            .forEach { assertNotNull(ctx.getDrawable(it), "drawable $it") }
    }
}
