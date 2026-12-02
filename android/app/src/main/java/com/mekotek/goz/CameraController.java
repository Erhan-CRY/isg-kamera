package com.mekotek.goz;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.ImageFormat;
import android.graphics.Matrix;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.SurfaceTexture;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Size;
import android.view.Surface;
import android.view.TextureView;

import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Small Camera2 controller used by both dataset capture and live recognition. */
public class CameraController {
    public interface CaptureCallback {
        void onCapture(byte[] jpeg);
        void onError(String message);
    }

    public interface ErrorCallback {
        void onCameraError(String message);
    }

    private final Activity activity;
    private final TextureView textureView;
    private final ErrorCallback errorCallback;
    private HandlerThread thread;
    private Handler background;
    private final Handler main = new Handler(android.os.Looper.getMainLooper());
    private CameraManager manager;
    private CameraDevice camera;
    private CameraCaptureSession session;
    private ImageReader jpegReader;
    private Surface previewSurface;
    private Size previewSize;
    private Size jpegSize;
    private String cameraId;
    private CameraCharacteristics characteristics;
    private boolean started;
    private boolean torch;
    private boolean captureInProgress;
    private boolean captureRequestComplete;
    private byte[] capturedJpeg;
    private CaptureCallback pendingCapture;

    public CameraController(Activity activity, TextureView textureView, ErrorCallback errorCallback) {
        this.activity = activity;
        this.textureView = textureView;
        this.errorCallback = errorCallback;
        manager = (CameraManager) activity.getSystemService(Context.CAMERA_SERVICE);
    }

    public void start() {
        if (started) return;
        if (activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(new String[]{Manifest.permission.CAMERA}, 41);
            return;
        }
        started = true;
        if (thread == null) {
            thread = new HandlerThread("MekotekCamera");
            thread.start();
            background = new Handler(thread.getLooper());
        }
        if (textureView.isAvailable()) openCamera();
        else textureView.setSurfaceTextureListener(surfaceListener);
    }

    public void stop() {
        started = false;
        try {
            if (session != null) session.close();
        } catch (Exception ignored) { }
        session = null;
        try {
            if (camera != null) camera.close();
        } catch (Exception ignored) { }
        camera = null;
        if (jpegReader != null) jpegReader.close();
        jpegReader = null;
        if (previewSurface != null) previewSurface.release();
        previewSurface = null;
        if (thread != null) {
            thread.quitSafely();
            thread = null;
            background = null;
        }
        captureInProgress = false;
        pendingCapture = null;
        capturedJpeg = null;
    }

    public boolean isTorchOn() {
        return torch;
    }

    public void toggleTorch() {
        torch = !torch;
        if (session != null) updatePreview();
    }

    public boolean hasFlash() {
        try {
            return characteristics != null && characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
        } catch (Exception ignored) {
            return false;
        }
    }

    public void capture(CaptureCallback callback) {
        if (camera == null || session == null || jpegReader == null) {
            callback.onError("Kamera hazır değil. Lütfen birkaç saniye bekleyin.");
            return;
        }
        if (captureInProgress) {
            callback.onError("Fotoğraf işleniyor, lütfen bekleyin.");
            return;
        }
        captureInProgress = true;
        captureRequestComplete = false;
        capturedJpeg = null;
        pendingCapture = callback;
        try {
            final CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            builder.addTarget(jpegReader.getSurface());
            builder.set(CaptureRequest.JPEG_QUALITY, (byte) 94);
            builder.set(CaptureRequest.JPEG_ORIENTATION, jpegOrientation());
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            if (torch) builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH);
            session.capture(builder.build(), captureCallback, background);
        } catch (Exception ex) {
            captureInProgress = false;
            pendingCapture = null;
            callback.onError("Fotoğraf alınamadı: " + ex.getMessage());
        }
    }

    private int jpegOrientation() {
        int sensor = 0;
        try {
            Integer value = characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
            if (value != null) sensor = value;
        } catch (Exception ignored) { }
        int rotation = activity.getWindowManager().getDefaultDisplay().getRotation();
        int degrees = rotation == Surface.ROTATION_90 ? 90 : rotation == Surface.ROTATION_180 ? 180 :
                rotation == Surface.ROTATION_270 ? 270 : 0;
        Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
        if (facing != null && facing == CameraCharacteristics.LENS_FACING_FRONT) {
            return (sensor + degrees) % 360;
        }
        return (sensor - degrees + 360) % 360;
    }

    private final TextureView.SurfaceTextureListener surfaceListener = new TextureView.SurfaceTextureListener() {
        @Override public void onSurfaceTextureAvailable(SurfaceTexture surface, int width, int height) {
            openCamera();
        }
        @Override public void onSurfaceTextureSizeChanged(SurfaceTexture surface, int width, int height) {
            configureTransform(width, height);
        }
        @Override public boolean onSurfaceTextureDestroyed(SurfaceTexture surface) { return true; }
        @Override public void onSurfaceTextureUpdated(SurfaceTexture surface) { }
    };

    private void openCamera() {
        if (!started || camera != null || background == null) return;
        try {
            String[] ids = manager.getCameraIdList();
            if (ids == null || ids.length == 0) {
                postError("Bu cihazda kullanılabilir kamera bulunamadı.");
                return;
            }
            cameraId = ids[0];
            for (String id : ids) {
                CameraCharacteristics c = manager.getCameraCharacteristics(id);
                Integer facing = c.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    cameraId = id;
                    break;
                }
            }
            characteristics = manager.getCameraCharacteristics(cameraId);
            StreamConfigurationMap map = characteristics.get(
                    CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            if (map == null) {
                postError("Kamera çözünürlükleri okunamadı.");
                return;
            }
            jpegSize = chooseJpeg(map.getOutputSizes(ImageFormat.JPEG));
            previewSize = choosePreview(map.getOutputSizes(SurfaceTexture.class), jpegSize);
            jpegReader = ImageReader.newInstance(jpegSize.getWidth(), jpegSize.getHeight(), ImageFormat.JPEG, 2);
            jpegReader.setOnImageAvailableListener(imageListener, background);
            if (activity.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                manager.openCamera(cameraId, cameraState, background);
            }
        } catch (SecurityException ex) {
            postError("Kamera izni verilmedi.");
        } catch (Exception ex) {
            postError("Kamera açılamadı: " + ex.getMessage());
        }
    }

    private final CameraDevice.StateCallback cameraState = new CameraDevice.StateCallback() {
        @Override public void onOpened(CameraDevice device) {
            camera = device;
            createSession();
        }
        @Override public void onDisconnected(CameraDevice device) {
            device.close();
            camera = null;
            postError("Kamera bağlantısı kesildi.");
        }
        @Override public void onError(CameraDevice device, int error) {
            device.close();
            camera = null;
            postError("Kamera hatası oluştu (kod " + error + ").");
        }
    };

    private void createSession() {
        if (camera == null || !textureView.isAvailable()) return;
        try {
            SurfaceTexture surfaceTexture = textureView.getSurfaceTexture();
            surfaceTexture.setDefaultBufferSize(previewSize.getWidth(), previewSize.getHeight());
            previewSurface = new Surface(surfaceTexture);
            camera.createCaptureSession(Arrays.asList(previewSurface, jpegReader.getSurface()),
                    new CameraCaptureSession.StateCallback() {
                        @Override public void onConfigured(CameraCaptureSession configured) {
                            session = configured;
                            updatePreview();
                            main.post(new Runnable() {
                                @Override public void run() {
                                    configureTransform(textureView.getWidth(), textureView.getHeight());
                                }
                            });
                        }
                        @Override public void onConfigureFailed(CameraCaptureSession failed) {
                            postError("Kamera oturumu başlatılamadı.");
                        }
                    }, background);
        } catch (Exception ex) {
            postError("Kamera önizlemesi başlatılamadı.");
        }
    }

    private void updatePreview() {
        if (camera == null || session == null || previewSurface == null) return;
        try {
            CaptureRequest.Builder builder = camera.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);
            builder.addTarget(previewSurface);
            builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
            if (torch) builder.set(CaptureRequest.FLASH_MODE, CaptureRequest.FLASH_MODE_TORCH);
            session.setRepeatingRequest(builder.build(), null, background);
        } catch (Exception ignored) { }
    }

    private final CameraCaptureSession.CaptureCallback captureCallback =
            new CameraCaptureSession.CaptureCallback() {
                @Override public void onCaptureCompleted(CameraCaptureSession session,
                                                         CaptureRequest request,
                                                         android.hardware.camera2.TotalCaptureResult result) {
                    captureRequestComplete = true;
                    dispatchCaptureIfReady();
                }
                @Override public void onCaptureFailed(CameraCaptureSession session,
                                                      CaptureRequest request,
                                                      android.hardware.camera2.CaptureFailure failure) {
                    captureInProgress = false;
                    final CaptureCallback callback = pendingCapture;
                    pendingCapture = null;
                    capturedJpeg = null;
                    if (callback != null) {
                        main.post(new Runnable() {
                            @Override public void run() { callback.onError("Kamera fotoğrafı yakalayamadı."); }
                        });
                    }
                }
            };

    private final ImageReader.OnImageAvailableListener imageListener =
            new ImageReader.OnImageAvailableListener() {
                @Override public void onImageAvailable(ImageReader reader) {
                    Image image = null;
                    try {
                        image = reader.acquireLatestImage();
                        if (image == null) return;
                        ByteBuffer buffer = image.getPlanes()[0].getBuffer();
                        byte[] bytes = new byte[buffer.remaining()];
                        buffer.get(bytes);
                        capturedJpeg = bytes;
                    } catch (Exception ignored) {
                    } finally {
                        if (image != null) image.close();
                    }
                    dispatchCaptureIfReady();
                }
            };

    private void dispatchCaptureIfReady() {
        if (!captureInProgress || !captureRequestComplete || capturedJpeg == null) return;
        final byte[] data = capturedJpeg;
        final CaptureCallback callback = pendingCapture;
        captureInProgress = false;
        capturedJpeg = null;
        pendingCapture = null;
        if (callback != null) {
            main.post(new Runnable() {
                @Override public void run() { callback.onCapture(data); }
            });
        }
    }

    private Size chooseJpeg(Size[] sizes) {
        List<Size> list = new ArrayList<Size>();
        if (sizes != null) list.addAll(Arrays.asList(sizes));
        Collections.sort(list, new Comparator<Size>() {
            @Override public int compare(Size a, Size b) {
                return b.getWidth() * b.getHeight() - a.getWidth() * a.getHeight();
            }
        });
        for (Size size : list) {
            if (size.getWidth() <= 1920 && size.getHeight() <= 1200) return size;
        }
        return list.isEmpty() ? new Size(1280, 720) : list.get(list.size() - 1);
    }

    private Size choosePreview(Size[] sizes, Size jpeg) {
        if (sizes == null || sizes.length == 0) return new Size(1280, 720);
        double targetRatio = jpeg.getWidth() / (double) jpeg.getHeight();
        Size best = null;
        double bestScore = Double.MAX_VALUE;
        for (Size size : sizes) {
            if (size.getWidth() > 1280 || size.getHeight() > 960) continue;
            double ratio = size.getWidth() / (double) size.getHeight();
            double ratioPenalty = Math.abs(ratio - targetRatio) * 3;
            double areaPenalty = Math.abs(size.getWidth() * size.getHeight() - 1280 * 720) / (double) (1280 * 720);
            double score = ratioPenalty + areaPenalty;
            if (score < bestScore) {
                bestScore = score;
                best = size;
            }
        }
        return best != null ? best : sizes[0];
    }

    private void configureTransform(int width, int height) {
        if (previewSize == null || width <= 0 || height <= 0) return;
        int rotation = activity.getWindowManager().getDefaultDisplay().getRotation();
        Matrix matrix = new Matrix();
        RectF viewRect = new RectF(0, 0, width, height);
        RectF bufferRect = new RectF(0, 0, previewSize.getHeight(), previewSize.getWidth());
        float cx = viewRect.centerX();
        float cy = viewRect.centerY();
        if (rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270) {
            bufferRect.offset(cx - bufferRect.centerX(), cy - bufferRect.centerY());
            matrix.setRectToRect(viewRect, bufferRect, Matrix.ScaleToFit.FILL);
            float scale = Math.max(height / (float) previewSize.getHeight(), width / (float) previewSize.getWidth());
            matrix.postScale(scale, scale, cx, cy);
            matrix.postRotate(90 * (rotation - 2), cx, cy);
        } else if (rotation == Surface.ROTATION_180) {
            matrix.postRotate(180, cx, cy);
        }
        textureView.setTransform(matrix);
    }

    private void postError(final String message) {
        main.post(new Runnable() {
            @Override public void run() {
                if (errorCallback != null) errorCallback.onCameraError(message);
            }
        });
    }
}
