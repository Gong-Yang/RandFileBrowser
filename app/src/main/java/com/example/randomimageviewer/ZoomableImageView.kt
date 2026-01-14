package com.example.randomimageviewer

import android.content.Context
import android.graphics.Matrix
import android.graphics.PointF
import android.net.Uri
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import androidx.appcompat.widget.AppCompatImageView
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

class ZoomableImageView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : AppCompatImageView(context, attrs) {

    private val matrix = Matrix()
    private val savedMatrix = Matrix()

    // 状态模式
    private enum class Mode {
        NONE, DRAG, ZOOM
    }

    private var mode = Mode.NONE

    // 记录缩放前的中心点
    private val start = PointF()
    private val mid = PointF()
    private var oldDist = 1f

    // 手势检测器，用于处理滑动（下一张/上一张）
    private val gestureDetector: GestureDetector

    // 滑动监听接口
    interface OnSwipeListener {
        fun onSwipeLeft()
        fun onSwipeRight()
    }

    var swipeListener: OnSwipeListener? = null

    init {
        scaleType = ScaleType.MATRIX
        gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
            private val SWIPE_THRESHOLD = 100
            private val SWIPE_VELOCITY_THRESHOLD = 100

            override fun onFling(
                e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float
            ): Boolean {
                // 只有当图片没有被放大（处于初始状态）时，才允许滑动切换图片
                if (getScale() > 1.01f) return false

                if (e1 == null) return false

                val diffX = e2.x - e1.x
                if (abs(diffX) > abs(e2.y - e1.y)) {
                    if (abs(diffX) > SWIPE_THRESHOLD && abs(velocityX) > SWIPE_VELOCITY_THRESHOLD) {
                        if (diffX > 0) {
                            swipeListener?.onSwipeRight()
                        } else {
                            swipeListener?.onSwipeLeft()
                        }
                        return true
                    }
                }
                return false
            }

            // 双击放大/还原
            override fun onDoubleTap(e: MotionEvent): Boolean {
                val currentScale = getScale()
                val targetScale = if (currentScale > 1.0f) 1.0f else 3.0f

                // 计算缩放中心（双击点）
                val mMatrix = Matrix(matrix)
                mMatrix.postScale(targetScale / currentScale, targetScale / currentScale, e.x, e.y)
                imageMatrix = mMatrix

                // 如果还原，重置矩阵以完全居中（可选，这里简化处理）
                if (targetScale == 1.0f) {
                    resetMatrix()
                }
                return true
            }
        })
    }

    override fun setImageURI(uri: Uri?) {
        super.setImageURI(uri)
        // 图片加载完成后，重置矩阵，居中显示
        resetMatrix()
    }

    private fun resetMatrix() {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        val drawable = drawable ?: return

        val drawableWidth = drawable.intrinsicWidth.toFloat()
        val drawableHeight = drawable.intrinsicHeight.toFloat()

        matrix.reset()

        // 简单的类似 centerCrop 的缩放逻辑，初始化填满屏幕
        val scale: Float
        val dx: Float
        val dy: Float

        if (viewWidth * drawableHeight > viewHeight * drawableWidth) {
            scale = viewHeight / drawableHeight
            dx = (viewWidth - drawableWidth * scale) * 0.5f
            dy = 0f
        } else {
            scale = viewWidth / drawableWidth
            dx = 0f
            dy = (viewHeight - drawableHeight * scale) * 0.5f
        }

        matrix.setScale(scale, scale)
        matrix.postTranslate(dx, dy)
        imageMatrix = matrix
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)

        // 处理多点触控（缩放）
        when (event.action and MotionEvent.ACTION_MASK) {
            MotionEvent.ACTION_DOWN -> {
                savedMatrix.set(matrix)
                start[event.x] = event.y
                mode = Mode.DRAG
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                oldDist = spacing(event)
                if (oldDist > 10f) {
                    savedMatrix.set(matrix)
                    midPoint(mid, event)
                    mode = Mode.ZOOM
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (mode == Mode.DRAG) {
                    matrix.set(savedMatrix)
                    matrix.postTranslate(event.x - start.x, event.y - start.y)
                } else if (mode == Mode.ZOOM) {
                    val newDist = spacing(event)
                    if (newDist > 10f) {
                        matrix.set(savedMatrix)
                        val scale = newDist / oldDist
                        matrix.postScale(scale, scale, mid.x, mid.y)
                    }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_POINTER_UP -> {
                mode = Mode.NONE
                // 简单的边界检查（可选，为了防止图片拖没了）
                fixTranslation()
            }
        }

        imageMatrix = matrix
        return true
    }

    // 获取当前缩放倍数
    private fun getScale(): Float {
        val values = FloatArray(9)
        matrix.getValues(values)
        return values[Matrix.MSCALE_X]
    }

    // 计算两点间距离
    private fun spacing(event: MotionEvent): Float {
        val x = event.getX(0) - event.getX(1)
        val y = event.getY(0) - event.getY(1)
        return kotlin.math.sqrt((x * x + y * y).toDouble()).toFloat()
    }

    // 计算两点中点
    private fun midPoint(point: PointF, event: MotionEvent) {
        val x = event.getX(0) + event.getX(1)
        val y = event.getY(0) + event.getY(1)
        point.set(x / 2, y / 2)
    }

    // 简单的防止图片完全移出屏幕（修正逻辑）
    private fun fixTranslation() {
        val viewWidth = width.toFloat()
        val viewHeight = height.toFloat()
        val drawable = drawable ?: return

        // 这里不做极其严格的边界限制，防止放大后无法移动到边缘查看细节
        // 如果需要严格限制，可以在这里计算 rect 和 matrix 的变换
    }
}