package com.neoplayer.app.ui.replaystory

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.ClipData
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

internal suspend fun exportStoryCard(context: Context, bitmap: Bitmap, gallery: Boolean): Uri = withContext(Dispatchers.IO) {
    if(gallery) {
        check(Build.VERSION.SDK_INT>=29)
        val values=ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,"Neo-Replay-${UUID.randomUUID()}.png")
            put(MediaStore.Images.Media.MIME_TYPE,"image/png")
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/Neo Replay")
            put(MediaStore.Images.Media.IS_PENDING,1)
        }
        val resolver=context.contentResolver
        val uri=checkNotNull(resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values))
        try {
            checkNotNull(resolver.openOutputStream(uri)).use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
            check(resolver.update(uri,ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) },null,null)>0)
            uri
        } catch(t: Exception) { resolver.delete(uri,null,null);throw t }
    } else {
        val folder=File(context.cacheDir,"replay-posters").apply { mkdirs() }
        folder.listFiles()?.filter { it.lastModified()<System.currentTimeMillis()-86400000 }?.forEach { it.delete() }
        val file=File(folder,"neo-replay-${UUID.randomUUID()}.png")
        file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
        FileProvider.getUriForFile(context,"${context.packageName}.fileprovider",file)
    }
}
internal fun shareStoryCard(context: Context,uri: Uri) {
    val intent=Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM,uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData=ClipData.newUri(context.contentResolver,"Neo Replay",uri) }
    context.startActivity(Intent.createChooser(intent,"Share Neo Replay"))
}
