import java.awt.Color
import java.awt.Font
import java.awt.Graphics2D
import java.awt.image.BufferedImage
import java.util.Timer
import kotlin.concurrent.timerTask
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

class ImageProcessor(private val srcImage: BufferedImage) {
    val width: Int = srcImage.width
    val height: Int = srcImage.height

    // 元のピクセルデータ（ARGBのInt配列として保持すると高速）
    private val srcPixels = IntArray(width * height).apply {
        srcImage.getRGB(0, 0, width, height, this, 0, width)
    }

    // 現在の処理中ピクセル
    var pixels = IntArray(width * height)
        private set

    // 録画されたフレームのリスト
    val frames = mutableListOf<IntArray>()

    // インライン化で高階関数のオーバーヘッドをゼロにし、JSのループより高速化
    inline fun loop(action: (x: Int, y: Int, w: Int, h: Int) -> Unit) {
        for (y in 0 until height) {
            for (x in 0 until width) {
                action(x, y, width, height)
            }
        }
    }

    fun reset() {
        // アルファ値を255(0xFF000000)に強制しつつコピー
        loop { x, y, w, _ ->
            val i = y * w + x
            val srcColor = srcPixels[i]
            // JS版のd[i+3]=0xffに相当（不透明度100%）
            pixels[i] = srcColor or (0xFF shl 24)
        }
    }

    fun copy(dest: IntArray, src: IntArray) {
        loop { x, y, w, _ ->
            val i = y * w + x
            dest[i] = src[i] or (0xFF shl 24)
        }
    }

    fun move(xOffset: Int, yOffset: Int, colorMask: Int) {
        val tmpPixels = IntArray(width * height)
        copy(tmpPixels, pixels)

        loop { x, y, w, h ->
            val i = y * w + x
            val targetX = x + xOffset
            val targetY = y + yOffset
            val j = targetY * w + targetX

            if (targetY in 0 until h && targetX in 0 until w) {
                val current = tmpPixels[i]
                val source = pixels[j]

                // ビットマスクによる色チャンネル判定(1:R, 2:G, 4:B)
                val r = if ((colorMask and 0x1) != 0) (source shr 16 and 0xFF) else (current shr 16 and 0xFF)
                val g = if ((colorMask and 0x2) != 0) (source shr 8 and 0xFF) else (current shr 8 and 0xFF)
                val b = if ((colorMask and 0x4) != 0) (source and 0xFF) else (current shr 0 and 0xFF)

                tmpPixels[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        pixels = tmpPixels
    }

    fun horizontalWave(nWaves: Int, percent: Double, offset: Double) {
        val tmpPixels = IntArray(width * height)
        copy(tmpPixels, pixels)

        val waveFreq = (nWaves * PI * 2) / height
        val waveOffset = (offset * nWaves * PI * 2) / 100
        val radius = (width * percent) / 100

        loop { x, y, w, _ ->
            val xOffset = floor(sin(y * waveFreq + waveOffset) * radius).toInt()
            val i = y * w + x
            val targetX = x + xOffset
            val j = y * w + targetX

            if (targetX in 0 until w) {
                tmpPixels[i] = pixels[j]
            }
        }
        pixels = tmpPixels
    }

    fun verticalWave(nWaves: Int, percent: Double, offset: Double) {
        val tmpPixels = IntArray(width * height)
        copy(tmpPixels, pixels)

        val waveFreq = (nWaves * PI * 2) / height
        val waveOffset = (offset * nWaves * PI * 2) / 100
        val radius = (width * percent) / 100

        loop { x, y, w, h ->
            val yOffset = floor(sin(x * waveFreq + waveOffset) * radius).toInt()
            val i = y * w + x
            val targetY = y + yOffset
            val j = targetY * w + x

            if (targetY in 0 until h) {
                tmpPixels[i] = pixels[j]
            }
        }
        pixels = tmpPixels
    }

    fun snapshot() {
        frames.add(pixels.clone())
        pixels = IntArray(width * height)
    }
}

// 実行エントリーポイント（シミュレーション）
fun main() {
    val width = 250
    val height = 250

    // 1. JavaScriptのCanvas初期化に相当する部分（バッファの作成と文字描画）
    val canvas = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
    val g2d: Graphics2D = canvas.createGraphics()

    g2d.color = Color.WHITE
    g2d.font = Font("Times New Roman", Font.PLAIN, 54)
    g2d.drawString("Kotlin", 10, 120) // JavaScriptの描画
    g2d.dispose()

    // 2. エフェクト処理の実行
    val ip = ImageProcessor(canvas)
    for (i in 0 until 20) {
        val offset = (100.0 / 10.0) * i
        ip.reset()

        val xOffset = if (i < 10) i else 20 - i
        ip.move(xOffset, xOffset, 0x1)
        ip.move(-xOffset, -xOffset, 0x2)
        ip.horizontalWave(1, 4.0, offset)
        ip.verticalWave(1, 2.0, offset)
        ip.snapshot()
    }

    // 3. アニメーションタイマー（JavaScriptのsetIntervalに相当）
    var frameIndex = 0
    val timer = Timer()

    println("アニメーション開始 (20フレームをループ再生します)...")
    timer.scheduleAtFixedRate(timerTask {
        val currentFramePixels = ip.frames[frameIndex]

        // ここで描画や確認を行います。
        // 例: 各フレームの左上のピクセル色を出力して動いているか確認
        val samplePixel = currentFramePixels[0]
        println("Frame $frameIndex を再生中... (Sample Pixel Hex: ${Integer.toHexString(samplePixel)})")

        frameIndex = (frameIndex + 1) % ip.frames.size
    }, 0, 100) // 100ms 間隔
}
