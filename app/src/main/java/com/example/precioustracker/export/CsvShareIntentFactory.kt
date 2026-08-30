package com.example.precioustracker.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.precioustracker.R
import java.io.File

object CsvShareIntentFactory {
    fun createShareIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, context.getString(R.string.export_chooser_title))
    }
}
