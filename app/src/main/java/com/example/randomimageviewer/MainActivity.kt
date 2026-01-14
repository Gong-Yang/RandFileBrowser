package com.example.randomimageviewer

import android.Manifest
import android.content.ContentUris
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.ImageView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import java.util.Random

class MainActivity : AppCompatActivity() {

    private lateinit var imageView: ImageView
    private lateinit var gestureDetector: GestureDetector

    // 存储所有系统图片的 URI
    private val allImageUris = mutableListOf<Uri>()
    // 历史记录栈，用于“右滑上一张”
    private val historyStack = mutableListOf<Uri>()

    // 权限请求码
    private val PERMISSION_REQUEST_CODE = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        imageView = findViewById(R.id.imageView)

        // 初始化手势检测器
        gestureDetector = GestureDetector(this, MyGestureListener())

        // 设置触摸监听，将触摸事件交给手势检测器处理
        imageView.setOnTouchListener { _, event ->
            gestureDetector.onTouchEvent(event)
            true
        }

        // 检查并请求权限
        checkAndRequestPermissions()
    }

    /**
     * 检查权限，如果有权限则加载图片
     */
    private fun checkAndRequestPermissions() {
        val permissionToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_IMAGES
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

        if (ContextCompat.checkSelfPermission(this, permissionToRequest) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(permissionToRequest), PERMISSION_REQUEST_CODE)
        } else {
            // 已有权限，开始加载
            loadSystemImages()
        }
    }

    /**
     * 处理权限请求结果
     */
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

    /**
     * 扫描系统所有图片并加载第一张随机图
     */
    private fun loadSystemImages() {
        // 在后台线程扫描，防止卡顿（简单起见这里直接在主线程，如果图片极多建议用线程）
        // 这里的 projection 指定我们只需要 ID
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

    /**
     * 显示一张随机图片
     */
    private fun showRandomImage() {
        if (allImageUris.isEmpty()) return

        val randomIndex = Random().nextInt(allImageUris.size)
        val randomUri = allImageUris[randomIndex]

        // 将当前显示的图片（如果存在）保存到历史记录，除非我们是从历史记录回来的
        // 简化逻辑：每次调用 showRandomImage 都是新图片，先保存当前图片到历史
        if (imageView.drawable != null) {
            // 注意：这里需要获取当前显示的 URI，稍微有点复杂。
            // 为了简化代码，我们采用另一种逻辑：
            // showNextImage() 负责入栈并显示新图，showPreviousImage() 负责出栈。
            // 所以这个函数只负责显示，不负责逻辑。
        }
        displayImage(randomUri)
    }

    private fun displayImage(uri: Uri) {
        // 使用系统原生的方式加载 URI
        imageView.setImageURI(uri)
    }

    /**
     * 逻辑：下一张（新的随机）
     */
    private fun showNextImage() {
        if (allImageUris.isEmpty()) return

        // 1. 将当前图片 URI 加入历史记录（如果是第一次启动，没有 URI，忽略）
        // 这里我们为了简单，每次随机后，把结果存入 historyStack
        // 但我们需要获取当前的 Uri。这里用 Tag 存一下当前 Uri 是个简单的 trick
        val currentUri = imageView.getTag() as? Uri
        if (currentUri != null) {
            historyStack.add(currentUri)
        }

        // 2. 随机一张新的
        val randomIndex = Random().nextInt(allImageUris.size)
        val newUri = allImageUris[randomIndex]

        imageView.setTag(newUri) // 更新 Tag
        imageView.setImageURI(newUri)
    }

    /**
     * 逻辑：上一张（从历史记录回退）
     */
    private fun showPreviousImage() {
        if (historyStack.isEmpty()) {
            Toast.makeText(this, "没有上一张了", Toast.LENGTH_SHORT).show()
            return
        }

        // 从栈顶弹出
        val lastUri = historyStack.removeAt(historyStack.size - 1)

        imageView.setTag(lastUri)
        imageView.setImageURI(lastUri)
    }

    /**
     * 手势监听内部类
     */
    inner class MyGestureListener : GestureDetector.SimpleOnGestureListener() {
        private val SWIPE_THRESHOLD = 100 // 滑动距离阈值
        private val SWIPE_VELOCITY_THRESHOLD = 100 // 滑动速度阈值

        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float
        ): Boolean {
            if (e1 == null) return false

            val diffX = e2.x - e1.x

            // 判断是否是水平滑动
            if (Math.abs(diffX) > Math.abs(e2.y - e1.y)) {
                // 向右滑 (diffX > 0) -> 上一张
                if (Math.abs(diffX) > SWIPE_THRESHOLD && Math.abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                    if (diffX > 0) {
                        showPreviousImage()
                    } else {
                        // 向左滑 (diffX < 0) -> 下一张
                        showNextImage()
                    }
                    return true
                }
            }
            return false
        }
    }
}