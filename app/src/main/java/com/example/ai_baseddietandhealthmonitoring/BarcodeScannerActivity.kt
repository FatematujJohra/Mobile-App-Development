package com.example.ai_baseddietandhealthmonitoring

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.DrawableCompat
import com.google.mlkit.vision.barcode.BarcodeScanner
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import kotlin.OptIn // Fixed Error 1: Import OptIn

class BarcodeScannerActivity : ComponentActivity() {

    companion object {
        const val EXTRA_FOOD_NAME = "extra_food_name"
        const val EXTRA_BARCODE = "extra_barcode"
        const val EXTRA_CALORIES = "extra_calories"
        const val EXTRA_CARBS = "extra_carbs"
        const val EXTRA_PROTEIN = "extra_protein"
        const val EXTRA_FAT = "extra_fat"
    }

    private lateinit var previewView: PreviewView
    private lateinit var resultText: TextView
    private lateinit var useFoodButton: Button
    private lateinit var cameraExecutor: ExecutorService
    private val barcodeScanner: BarcodeScanner by lazy {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }

    private val foodRepository by lazy {
        FoodDatabaseRepository()
    }

    @Volatile
    private var isScanning = true
    private var scannedFood: FoodDatabaseItem? = null
    private var scannedBarcode: String? = null

    private val cameraPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                startCamera()
            } else {
                resultText.text = "Camera permission is required."
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        cameraExecutor = Executors.newSingleThreadExecutor()
        createUI()

        if (hasCameraPermission()) {
            startCamera()
        } else {
            cameraPermissionLauncher.launch(
                Manifest.permission.CAMERA
            )
        }
    }

    private fun createUI() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(20, 20, 20, 20)
        }

        val title = TextView(this).apply {
            text = "Food Barcode Scanner"
            textSize = 24f
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 16)
        }

        val scanButton = Button(this).apply {
            text = "Scan Again"
            isAllCaps = false
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                android.graphics.Color.rgb(98, 70, 199)
            )
            val scanIcon = ContextCompat.getDrawable(
                this@BarcodeScannerActivity,
                R.drawable.ic_scan_barcode
            )?.mutate()
            scanIcon?.let {
                DrawableCompat.setTint(it, android.graphics.Color.WHITE)
                setCompoundDrawablesWithIntrinsicBounds(it, null, null, null)
                compoundDrawablePadding = dp(8)
            }
            setPadding(dp(20), dp(8), dp(20), dp(8))
            setOnClickListener {
                isScanning = true
                scannedFood = null
                scannedBarcode = null
                useFoodButton.visibility = android.view.View.GONE
                resultText.text = "Point the camera at a food barcode."
            }
        }

        previewView = PreviewView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        resultText = TextView(this).apply {
            text = "Point the camera at a food barcode."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(8, 16, 8, 16)
        }

        useFoodButton = Button(this).apply {
            text = "✓  Use this food"
            isAllCaps = false
            textSize = 16f
            setTextColor(android.graphics.Color.WHITE)
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                android.graphics.Color.rgb(46, 145, 96)
            )
            visibility = android.view.View.GONE
            setOnClickListener {
                val barcode = scannedBarcode ?: return@setOnClickListener
                val food = scannedFood
                setResult(
                    RESULT_OK,
                    android.content.Intent().apply {
                        putExtra(EXTRA_FOOD_NAME, food?.name.orEmpty())
                        putExtra(EXTRA_BARCODE, barcode)
                        food?.calories?.let { putExtra(EXTRA_CALORIES, it) }
                        food?.carbs?.let { putExtra(EXTRA_CARBS, it) }
                        food?.protein?.let { putExtra(EXTRA_PROTEIN, it) }
                        food?.fat?.let { putExtra(EXTRA_FAT, it) }
                    }
                )
                finish()
            }
        }

        val resultScroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                0.5f
            )
            addView(resultText)
        }

        root.addView(title)
        root.addView(
            scanButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                dp(52)
            ).apply {
                gravity = Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(12)
            }
        )
        root.addView(
            TextView(this).apply {
                text = "Align the food barcode inside the scan frame"
                textSize = 14f
                gravity = Gravity.CENTER
                setTextColor(android.graphics.Color.rgb(92, 86, 112))
                setPadding(dp(8), 0, dp(8), dp(12))
                val scanIcon = ContextCompat.getDrawable(
                    this@BarcodeScannerActivity,
                    R.drawable.ic_scan_barcode
                )?.mutate()
                scanIcon?.let {
                    DrawableCompat.setTint(
                        it,
                        android.graphics.Color.rgb(98, 70, 199)
                    )
                    setCompoundDrawablesWithIntrinsicBounds(null, it, null, null)
                    compoundDrawablePadding = dp(6)
                }
            },
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        )
        root.addView(
            useFoodButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(52)
            ).apply {
                bottomMargin = dp(8)
            }
        )
        root.addView(previewView)
        root.addView(resultScroll)

        setContentView(root)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({
            try {
                val cameraProvider = cameraProviderFuture.get()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                val imageAnalysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(
                        ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST
                    )
                    .build()

                imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                    analyzeImage(imageProxy)
                }

                cameraProvider.unbindAll()

                cameraProvider.bindToLifecycle(
                    this,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    imageAnalysis
                )

            } catch (e: Exception) {
                runOnUiThread {
                    resultText.text = "Could not start camera: ${e.message}"
                }
            }
        }, ContextCompat.getMainExecutor(this))
    }

    @OptIn(ExperimentalGetImage::class) // Fixed Error 2: Fully supported OptIn declaration
    private fun analyzeImage(imageProxy: ImageProxy) {
        if (!isScanning) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage == null) {
            imageProxy.close()
            return
        }

        val inputImage = InputImage.fromMediaImage(
            mediaImage,
            imageProxy.imageInfo.rotationDegrees
        )

        barcodeScanner.process(inputImage)
            .addOnSuccessListener { barcodes ->
                val barcodeValue = barcodes
                    .firstOrNull { !it.rawValue.isNullOrBlank() }
                    ?.rawValue

                if (!barcodeValue.isNullOrBlank() && isScanning) {
                    isScanning = false
                    scannedBarcode = barcodeValue
                    searchFood(barcodeValue)
                }
            }
            .addOnFailureListener {
                runOnUiThread {
                    resultText.text = "Unable to scan. Try again."
                }
            }
            .addOnCompleteListener {
                imageProxy.close()
            }
    }

    private fun searchFood(barcode: String) {
        runOnUiThread {
            resultText.text = "Barcode: $barcode\nSearching food information..."
        }

        foodRepository.getFoodByBarcode(
            barcode = barcode,
            onResult = { food ->
                runOnUiThread {
                    if (food != null) {
                        scannedFood = food
                        resultText.text = """
                            Food Found!

                            Name: ${food.name}
                            Barcode: ${food.barcode}

                            Calories: ${food.calories?.let { "%.0f kcal".format(it) } ?: "Not listed"} / 100g
                            Carbs: ${food.carbs?.let { "$it g" } ?: "Not listed"}
                            Protein: ${food.protein?.let { "$it g" } ?: "Not listed"}
                            Fat: ${food.fat?.let { "$it g" } ?: "Not listed"}

                            Serving size: ${food.servingSize}
                        """.trimIndent()
                        useFoodButton.text = "✓  Use this food"
                        useFoodButton.visibility = android.view.View.VISIBLE
                    } else {
                        scannedFood = null
                        useFoodButton.text = "Enter food details manually"
                        useFoodButton.visibility = android.view.View.VISIBLE
                        resultText.text = """
                            Barcode scanned, but this product isn't in the food database.

                            Barcode: $barcode

                            You can still enter the food name and nutrition values manually.
                        """.trimIndent()
                    }
                }
            },
            onError = { error ->
                runOnUiThread {
                    scannedFood = null
                    useFoodButton.text = "Enter food details manually"
                    useFoodButton.visibility =
                        if (scannedBarcode != null) android.view.View.VISIBLE else android.view.View.GONE
                    resultText.text = """
                        Failed to get food information.

                        Barcode: $barcode
                        Error: $error
                    """.trimIndent()
                }
            }
        )
    }

    override fun onDestroy() {
        super.onDestroy()

        if (::cameraExecutor.isInitialized) {
            cameraExecutor.shutdown()
        }
        barcodeScanner.close()
    }
}