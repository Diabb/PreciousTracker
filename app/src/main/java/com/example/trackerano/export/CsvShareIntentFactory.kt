package com.example.trackerano.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File

object CsvShareIntentFactory {
    fun createShareIntent(context: Context, file: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "Exporter PreciousTracker")
    }
}
