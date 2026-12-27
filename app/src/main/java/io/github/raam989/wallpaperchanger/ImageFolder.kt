package io.github.raam989.wallpaperchanger

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document

/** Reads the picture list of a folder the user picked in the system file picker. */
object ImageFolder {
    /** Document ids of the images directly inside [folder]. Throws if access was lost. */
    fun list(resolver: ContentResolver, folder: String): List<String> {
        val tree = Uri.parse(folder)
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(
            tree, DocumentsContract.getTreeDocumentId(tree),
        )
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_MIME_TYPE)
        val images = mutableListOf<String>()
        resolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val mime = cursor.getString(1).orEmpty()
                if (mime.startsWith("image/") && mime != "image/svg+xml") images += cursor.getString(0)
            }
        }
        return images.sortedBy { it.lowercase() }
    }

    fun imageUri(folder: String, image: String): Uri =
        DocumentsContract.buildDocumentUriUsingTree(Uri.parse(folder), image)

    /** Where the folder picker should open to show [folder]. */
    fun start(folder: String): Uri {
        val tree = Uri.parse(folder)
        return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
    }

    /** "primary:Pictures/Home/sea.jpg" becomes "sea.jpg". */
    fun name(image: String): String = image.substringAfterLast('/').substringAfterLast(':')

    /** "primary:Pictures/Home" becomes "Pictures/Home". */
    fun label(folder: String): String =
        DocumentsContract.getTreeDocumentId(Uri.parse(folder)).substringAfter(':').ifEmpty { "/" }
}
