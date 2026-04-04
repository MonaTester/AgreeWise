package com.example.agreewise.ui.scan

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.util.Log
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.OptIn
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.bumptech.glide.Glide
import com.example.agreewise.R
import com.example.agreewise.databinding.FragmentScanBinding
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ScanFragment : Fragment() {

    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!
    
    private lateinit var cameraExecutor: ExecutorService
    private var camera: Camera? = null
    private var currentExtractedText = ""
    private var detectionStartTime = 0L
    private val autoNavigateDelay = 5000L
    private var isNavigating = false
    
    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)

    private val requestPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) startCamera() else findNavController().navigateUp()
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        cameraExecutor = Executors.newSingleThreadExecutor()
        loadUserProfile()

        if (allPermissionsGranted()) startCamera() else requestPermissionLauncher.launch(Manifest.permission.CAMERA)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        
        // Listen to the container to catch ALL touches
        binding.cameraContainer.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN) {
                val x = event.x
                val y = event.y
                
                // 1. Visual Feedback
                showFocusRing(x, y)
                
                // 2. Camera Action
                val cameraControl = camera?.cameraControl
                if (cameraControl != null) {
                    val factory = binding.previewView.meteringPointFactory
                    val point = factory.createPoint(x, y)
                    
                    // We use both AF (Auto Focus) and AE (Auto Exposure) 
                    // This creates the "blink/adjustment" effect seen in system camera apps
                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                        .build()
                    
                    cameraControl.startFocusAndMetering(action)
                    Log.d("ScanFragment", "Focus/Exposure triggered at $x, $y")
                }
                return@setOnTouchListener true
            }
            false
        }
    }

    private fun showFocusRing(x: Float, y: Float) {
        val ring = binding.focusRing
        
        // Cancel any existing animation
        ring.animate().cancel()
        
        // Position immediately (translation is more reliable for FrameLayout)
        ring.translationX = x - (ring.width / 2f)
        ring.translationY = y - (ring.height / 2f)
        
        ring.visibility = View.VISIBLE
        ring.alpha = 1.0f
        ring.scaleX = 1.3f
        ring.scaleY = 1.3f
        
        ring.animate()
            .scaleX(1.0f)
            .scaleY(1.0f)
            .alpha(0f)
            .setDuration(600)
            .withEndAction { ring.visibility = View.INVISIBLE }
            .start()
    }

    private fun allPermissionsGranted() = ContextCompat.checkSelfPermission(
        requireContext(), Manifest.permission.CAMERA
    ) == PackageManager.PERMISSION_GRANTED

    private fun startCamera() {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext())
        cameraProviderFuture.addListener({
            val cameraProvider: ProcessCameraProvider = cameraProviderFuture.get()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.previewView.surfaceProvider)
            }

            val imageAnalyzer = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
                .also {
                    it.setAnalyzer(cameraExecutor) { imageProxy ->
                        processImageProxy(imageProxy)
                    }
                }

            try {
                cameraProvider.unbindAll()
                camera = cameraProvider.bindToLifecycle(
                    viewLifecycleOwner, 
                    CameraSelector.DEFAULT_BACK_CAMERA, 
                    preview, 
                    imageAnalyzer
                )
            } catch (exc: Exception) {
                Log.e("ScanFragment", "Binding failed", exc)
            }
        }, ContextCompat.getMainExecutor(requireContext()))
    }

    @OptIn(ExperimentalGetImage::class)
    private fun processImageProxy(imageProxy: ImageProxy) {
        if (isNavigating) {
            imageProxy.close()
            return
        }

        val mediaImage = imageProxy.image
        if (mediaImage != null) {
            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    if (visionText.text.isNotBlank() && visionText.text.length > 50) {
                        currentExtractedText = visionText.text
                        if (detectionStartTime == 0L) detectionStartTime = System.currentTimeMillis()
                        
                        activity?.runOnUiThread {
                            binding.overlayView.updateOverlay(visionText.textBlocks)
                        }
                        
                        if (System.currentTimeMillis() - detectionStartTime > autoNavigateDelay) {
                            captureAndNavigate()
                        }
                    } else {
                        detectionStartTime = 0L
                        activity?.runOnUiThread { binding.overlayView.updateOverlay(emptyList()) }
                    }
                }
                .addOnCompleteListener { imageProxy.close() }
        } else {
            imageProxy.close()
        }
    }

    private fun captureAndNavigate() {
        if (!isNavigating && currentExtractedText.isNotBlank()) {
            isNavigating = true
            activity?.runOnUiThread {
                val bundle = Bundle().apply {
                    putString("contract_text", currentExtractedText)
                    putString("title", currentExtractedText.lines().firstOrNull()?.take(50) ?: "Auto Scan")
                }
                findNavController().navigate(R.id.action_scan_to_results, bundle)
            }
        }
    }

    private fun loadUserProfile() {
        val user = FirebaseAuth.getInstance().currentUser ?: return
        val database = FirebaseDatabase.getInstance().getReference("users").child(user.uid)
        database.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val photoUrl = snapshot.child("photoUrl").getValue(String::class.java)
                if (!photoUrl.isNullOrEmpty() && isAdded) {
                    Glide.with(requireContext()).load(photoUrl).circleCrop().into(binding.userProfile)
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    override fun onDestroyView() {
        super.onDestroyView()
        cameraExecutor.shutdown()
        recognizer.close()
        _binding = null
    }
}