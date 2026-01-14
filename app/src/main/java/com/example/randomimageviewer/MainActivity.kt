package com.example.randomimageviewer

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Random

class MainActivity : AppCompatActivity(), ZoomableImageView.OnSwipeListener {

    // 注意这里类型改为 ZoomableImageView
    private lateinit var imageView: ZoomableImageView

    private val allImageUris = mutableListOf<Uri>()
    private val historyStack = mutableListOf<Uri>()
    private val PERMISSION_REQUEST_CODE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        imageView = findViewById(R.id.imageView)

        // 设置滑动监听器
        imageView.swipeListener = this

        checkAndRequestPermissions()
    }

    // --- 实现接口方法：处理滑动 ---

    override fun onSwipeLeft() {
        // 向左滑 -> 下一张
        showNextImage()
    }

    override fun onSwipeRight() {
        // 向右滑 -> 上一张
        showPreviousImage()
    }

    // --- 权限和加载逻辑保持不变 ---

    private fun checkAndRequestPermissions() {
        val permissionToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permissionToRequest) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(permissionToRequest), PERMISSION_REQUEST_CODE)
        } else {
            loadSystemImages()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == PERMISSION_REQUEST_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                loadSystemImages()
            } else {
                Toast.makeText(this, "没有权限无法查看图片", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun loadSystemImages() {
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val cursor = contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            null
        )

        cursor?.use {
            val idColumn = it.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            while (it.moveToNext()) {
                val id = it.getLong(idColumn)
                val contentUri = ContentUris.withAppendedId(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    id
                )
                allImageUris.add(contentUri)
            }
        }

        if (allImageUris.isNotEmpty()) {
            showRandomImage()
        } else {
            Toast.makeText(this, "系统中未找到图片", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRandomImage() {
        if (allImageUris.isEmpty()) return
        val randomIndex = Random().nextInt(allImageUris.size)
        val randomUri = allImageUris[randomIndex]
        // 直接调用 displayImage 即可，因为 setImageURI 内部会自动重置矩阵
        displayImage(randomUri)
    }

    private fun displayImage(uri: Uri) {
        imageView.setImageURI(uri)
        // 清理历史记录中的当前位置，防止逻辑混乱（可选优化）
    }

    private fun showNextImage() {
        if (allImageUris.isEmpty()) return

        val currentUri = imageView.getTag() as? Uri
        if (currentUri != null) {
            historyStack.add(currentUri)
        }

        val randomIndex = Random().nextInt(allImageUris.size)
        val newUri = allImageUris[randomIndex]

        imageView.setTag(newUri)
        imageView.setImageURI(newUri)
    }

    private fun showPreviousImage() {
        if (historyStack.isEmpty()) {
            Toast.makeText(this, "没有上一张了", Toast.LENGTH_SHORT).show()
            return
        }

        val lastUri = historyStack.removeAt(historyStack.size - 1)

        imageView.setTag(lastUri)
        imageView.setImageURI(lastUri)
    }
}