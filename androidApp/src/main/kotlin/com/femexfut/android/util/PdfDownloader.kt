package com.femexfut.android.util

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment

/**
 * Descarga el PDF de la cédula vía Android DownloadManager. El sistema lo
 * guarda en Downloads/ y notifica al usuario cuando termina.
 */
object PdfDownloader {
    fun downloadAndNotify(context: Context, url: String, bearer: String, filename: String) {
        val request = DownloadManager.Request(Uri.parse(url))
            .addRequestHeader("Authorization", "Bearer $bearer")
            .setTitle("Cédula arbitral")
            .setDescription("Descargando $filename...")
            .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, filename)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            .setMimeType("application/pdf")
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        dm.enqueue(request)
    }
}
