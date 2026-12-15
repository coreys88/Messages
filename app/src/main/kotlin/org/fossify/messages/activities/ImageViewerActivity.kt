package org.fossify.messages.activities

import android.content.Intent
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding
import com.bumptech.glide.Glide
import com.bumptech.glide.load.DataSource
import com.bumptech.glide.load.engine.GlideException
import com.bumptech.glide.request.RequestListener
import com.bumptech.glide.request.target.Target
import org.fossify.commons.extensions.beGone
import org.fossify.commons.extensions.showErrorToast
import org.fossify.commons.extensions.toast
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.messages.R
import org.fossify.messages.databinding.ActivityImageViewerBinding
import org.fossify.messages.extensions.launchViewIntent
import java.io.File

/** Shows a picture from a message full screen, with zoom, share, save and open-with. */
class ImageViewerActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_MIMETYPE = "mimetype"
        const val EXTRA_FILENAME = "filename"
        private const val MAX_SIZE = 4096
        private const val SHARED_DIR = "shared_images"
        /** Shared copies older than this are deleted; newer ones may still be read by the app they went to. */
        private const val SHARED_MAX_AGE_MS = 60 * 60 * 1000L
    }

    private lateinit var binding: ActivityImageViewerBinding
    private lateinit var uri: Uri
    private var mimetype = "image/*"
    private var filename = ""
    private var barVisible = true

    private val saveLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { target ->
        if (target != null) saveTo(target)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityImageViewerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        uri = intent.data ?: run { finish(); return }
        mimetype = intent.getStringExtra(EXTRA_MIMETYPE) ?: intent.type ?: "image/*"
        filename = intent.getStringExtra(EXTRA_FILENAME).orEmpty().ifEmpty { uri.lastPathSegment ?: "image" }

        ViewCompat.setOnApplyWindowInsetsListener(binding.imageViewerBar) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updatePadding(top = bars.top)
            insets
        }

        deleteOldSharedCopies()

        binding.imageViewerBack.setOnClickListener { finish() }
        binding.imageViewerShare.setOnClickListener { share() }
        binding.imageViewerSave.setOnClickListener { saveLauncher.launch(saveName()) }
        binding.imageViewerOpenWith.setOnClickListener { launchViewIntent(uri, mimetype, filename) }
        binding.imageViewerImage.onSingleTap = { toggleBar() }

        Glide.with(this)
            .load(uri)
            .override(MAX_SIZE, MAX_SIZE)
            .listener(object : RequestListener<Drawable> {
                override fun onLoadFailed(e: GlideException?, model: Any?, target: Target<Drawable>, isFirstResource: Boolean): Boolean {
                    binding.imageViewerProgress.beGone()
                    toast(R.string.image_viewer_failed)
                    return false
                }

                override fun onResourceReady(resource: Drawable, model: Any, target: Target<Drawable>?, dataSource: DataSource, isFirstResource: Boolean): Boolean {
                    binding.imageViewerProgress.beGone()
                    return false
                }
            })
            .into(binding.imageViewerImage)
    }

    private fun toggleBar() {
        barVisible = !barVisible
        binding.imageViewerBar.animate().alpha(if (barVisible) 1f else 0f).withEndAction {
            binding.imageViewerBar.visibility = if (barVisible) View.VISIBLE else View.INVISIBLE
        }.withStartAction { binding.imageViewerBar.visibility = View.VISIBLE }.start()
        val controller = WindowInsetsControllerCompat(window, binding.root)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (barVisible) controller.show(WindowInsetsCompat.Type.systemBars()) else controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun saveName(): String {
        val name = filename.substringAfterLast('/')
        if (name.contains('.')) return name
        val ext = android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mimetype) ?: "jpg"
        return "$name.$ext"
    }

    private fun saveTo(target: Uri) {
        ensureBackgroundThread {
            try {
                contentResolver.openInputStream(uri)!!.use { input ->
                    contentResolver.openOutputStream(target)!!.use { output -> input.copyTo(output) }
                }
                runOnUiThread { toast(org.fossify.commons.R.string.file_saved) }
            } catch (e: Exception) {
                runOnUiThread { showErrorToast(e) }
            }
        }
    }

    private fun sharedDir() = File(cacheDir, SHARED_DIR)

    /** Removes pictures copied for earlier shares, once the receiving app has had time to read them. */
    private fun deleteOldSharedCopies() {
        ensureBackgroundThread {
            val cutoff = System.currentTimeMillis() - SHARED_MAX_AGE_MS
            sharedDir().listFiles()?.forEach { if (it.lastModified() < cutoff) it.delete() }
        }
    }

    /** Copies the picture into the app's cache so other apps can read it, then opens the share sheet. */
    private fun share() {
        ensureBackgroundThread {
            try {
                val dir = sharedDir().apply { mkdirs() }
                val file = File(dir, saveName())
                contentResolver.openInputStream(uri)!!.use { input -> file.outputStream().use { input.copyTo(it) } }
                val shareUri = FileProvider.getUriForFile(this, "$packageName.provider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = mimetype
                    putExtra(Intent.EXTRA_STREAM, shareUri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                runOnUiThread { startActivity(Intent.createChooser(intent, getString(org.fossify.commons.R.string.share))) }
            } catch (e: Exception) {
                runOnUiThread { showErrorToast(e) }
            }
        }
    }
}
