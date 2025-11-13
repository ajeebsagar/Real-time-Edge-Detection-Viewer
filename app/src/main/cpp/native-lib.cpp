#include <jni.h>
#include <android/bitmap.h>
#include <android/log.h>
#include <string>

#include <opencv2/core.hpp>
#include <opencv2/imgproc.hpp>
#include <opencv2/imgcodecs.hpp>

#define LOG_TAG "NativeLib"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)
#define LOGI(...) __android_log_print(ANDROID_LOG_INFO,  LOG_TAG, __VA_ARGS__)

static cv::Mat bitmapToMat(JNIEnv* env, jobject bitmap) {
	AndroidBitmapInfo info;
	void* pixels = nullptr;
	if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) {
		LOGE("AndroidBitmap_getInfo failed");
		return {};
	}
	if (info.format != ANDROID_BITMAP_FORMAT_RGBA_8888) {
		LOGE("Bitmap format not RGBA_8888");
		return {};
	}
	if (AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) {
		LOGE("AndroidBitmap_lockPixels failed");
		return {};
	}
	cv::Mat mat(info.height, info.width, CV_8UC4, pixels);
	cv::Mat matCopy;
	mat.copyTo(matCopy);
	AndroidBitmap_unlockPixels(env, bitmap);
	return matCopy; // RGBA
}

static jobject matToBitmap(JNIEnv* env, const cv::Mat& rgba) {
	jclass bitmapCls = env->FindClass("android/graphics/Bitmap");
	jmethodID createBitmap = env->GetStaticMethodID(
		bitmapCls,
		"createBitmap",
		"(IILandroid/graphics/Bitmap$Config;)Landroid/graphics/Bitmap;");

	jclass configCls = env->FindClass("android/graphics/Bitmap$Config");
	jmethodID valueOf = env->GetStaticMethodID(configCls, "valueOf",
		"(Ljava/lang/String;)Landroid/graphics/Bitmap$Config;");
	jstring argb = env->NewStringUTF("ARGB_8888");
	jobject config = env->CallStaticObjectMethod(configCls, valueOf, argb);
	env->DeleteLocalRef(argb);

	jobject bitmap = env->CallStaticObjectMethod(
		bitmapCls,
		createBitmap,
		rgba.cols,
		rgba.rows,
		config);

	AndroidBitmapInfo info;
	void* pixels = nullptr;
	if (AndroidBitmap_getInfo(env, bitmap, &info) < 0) {
		LOGE("AndroidBitmap_getInfo out failed");
		return nullptr;
	}
	if (AndroidBitmap_lockPixels(env, bitmap, &pixels) < 0) {
		LOGE("AndroidBitmap_lockPixels out failed");
		return nullptr;
	}
	cv::Mat dst(info.height, info.width, CV_8UC4, pixels);
	if (rgba.type() == CV_8UC4) {
		rgba.copyTo(dst);
	} else if (rgba.type() == CV_8UC1) {
		cv::cvtColor(rgba, dst, cv::COLOR_GRAY2RGBA);
	} else {
		cv::Mat tmp;
		rgba.convertTo(tmp, CV_8UC4);
		tmp.copyTo(dst);
	}
	AndroidBitmap_unlockPixels(env, bitmap);
	return bitmap;
}

extern "C"
JNIEXPORT jobject JNICALL
Java_com_example_realtimeedges_NativeLib_processFrameBitmap(
	JNIEnv* env,
	jobject /*thiz*/,
	jobject inputBitmap,
	jint mode) {
	// mode: 0 = grayscale, 1 = canny edges
	cv::Mat rgba = bitmapToMat(env, inputBitmap);
	if (rgba.empty()) {
		return nullptr;
	}

	cv::Mat gray;
	cv::cvtColor(rgba, gray, cv::COLOR_RGBA2GRAY);

	if (mode == 0) {
		return matToBitmap(env, gray);
	}

	cv::Mat edges;
	const int lowThresh = 80;
	const int highThresh = 120;
	cv::Canny(gray, edges, lowThresh, highThresh, 3, false);

	return matToBitmap(env, edges);
}


