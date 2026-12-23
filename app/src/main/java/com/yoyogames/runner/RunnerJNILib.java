package com.yoyogames.runner;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.opengl.GLES20;

/**
 * Java side of the original GameMaker Android runner (libyoyo.so).
 * The class/field/method names and JNI signatures of the static callbacks below were
 * recovered from libyoyo.so itself (GetStaticMethodID string pairs), because libyoyo.so
 * resolves them by exact name+signature at start-up.
 * GameMaker features this game does not use (ads, achievements, IAP, push, cloud) are no-ops.
 */
public class RunnerJNILib {
    static { System.loadLibrary("c++_shared"); System.loadLibrary("yoyo"); }

    /** Read by libyoyo.so (GetStaticFieldID "ms_context", "Landroid/content/Context;"). */
    public static Context ms_context;

    // ---- natives exported by libyoyo.so; argument lists decoded from its AArch64 prologues ----
    // Startup: x2,x3,x4 = 3 jstrings, w5 = int      Process: w2..w5 = 4 ints, s0..s3 = 4 floats
    // TouchEvent: w2,w3 ints + s0,s1 floats          KeyEvent: w2..w5 = 4 ints      Pause/Resume: no args
    public static native void Startup(String apkPath, String saveDir, String pkgName, int sleepMargin);
    public static native int Process(int w, int h, int keypad, int orientation, float ax, float ay, float az, float extra);
    public static native void Resume();
    public static native void Pause();
    public static native void TouchEvent(int action, int pointerId, float x, float y);
    public static native void KeyEvent(int action, int keycode, int unicode, int source);

    private static void toast(final String s) {
        if (ms_context == null) return;
        android.util.Log.i("GunGodz", String.valueOf(s));
    }
    private static void openUrl(String u) {
        if (ms_context == null) return;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            ms_context.startActivity(i);
        } catch (Throwable ignored) {}
    }

    // ---- static callbacks invoked from libyoyo.so (name + exact signature verified from the binary) ----
    public static void OpenURL(String a0) { openUrl(a0); }  // (Ljava/lang/String;)V
    public static void SendHighScore(String a0, int a1) {  }  // (Ljava/lang/String;I)V
    public static void SendAchievement(String a0, float a1) {  }  // (Ljava/lang/String;F)V
    public static void IncrementAchievement(String a0, float a1) {  }  // (Ljava/lang/String;F)V
    public static void OpenAchievements() {  }  // ()V
    public static void OpenLeaderboards() {  }  // ()V
    public static int OsGetInfo() { return 0; }  // ()I
    public static void AchievementLoadFriends() {  }  // ()V
    public static void AchievementLoadLeaderboard(String a0, int a1, int a2, int a3) {  }  // (Ljava/lang/String;III)V
    public static Object CallExtensionFunction(String a0, String a1, int a2, double[] a3, Object[] a4) { return null; }  // (Ljava/lang/String;Ljava/lang/String;I[D[Ljava/lang/Object;)Ljava/lang/Object;
    public static void AchievementLoadPic(String a0) {  }  // (Ljava/lang/String;)V
    public static void AchievementShow(int a0, String a1, int a2) {  }  // (ILjava/lang/String;I)V
    public static void AchievementEvent(String a0) {  }  // (Ljava/lang/String;)V
    public static void AchievementGetInfo(String a0) {  }  // (Ljava/lang/String;)V
    public static void AchievementLogin() {  }  // ()V
    public static int AchievementLoginStatus() { return 0; }  // ()I
    public static void AchievementLogout() {  }  // ()V
    public static void EnableAds(int a0, int a1, int a2) {  }  // (III)V
    public static void MoveAds(int a0, int a1, int a2) {  }  // (III)V
    public static void AdsSetup(String a0) {  }  // (Ljava/lang/String;)V
    public static void DisableAds(int a0) {  }  // (I)V
    public static void AdsEvent(String a0) {  }  // (Ljava/lang/String;)V
    public static void AdsEventPreload(String a0) {  }  // (Ljava/lang/String;)V
    public static int AdsDisplayWidth(int a0) { return 0; }  // (I)I
    public static int AdsDisplayHeight(int a0) { return 0; }  // (I)I
    public static void LeaveRating(String a0, String a1, String a2, String a3) {  }  // (Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V
    public static void HttpGet(String a0, int a1) {  }  // (Ljava/lang/String;I)V
    public static void HttpPost(String a0, String a1, int a2) {  }  // (Ljava/lang/String;Ljava/lang/String;I)V
    public static void HttpRequest(String a0, String a1, String a2, byte[] a3, int a4) {  }  // (Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;[BI)V
    public static void ClearGamepads() {  }  // ()V
    public static void PlayMP3(String a0, int a1) {  }  // (Ljava/lang/String;I)V
    public static void StopMP3() {  }  // ()V
    public static void PauseMP3() {  }  // ()V
    public static void ResumeMP3() {  }  // ()V
    public static void SetMP3Volume(float a0) {  }  // (F)V
    public static boolean PlayingMP3() { return false; }  // ()Z
    public static int GetDefaultFrameBuffer() { int[] b = new int[1]; GLES20.glGetIntegerv(GLES20.GL_FRAMEBUFFER_BINDING, b, 0); return b[0]; }  // ()I
    public static void ShowMessage(String a0) { toast(a0); }  // (Ljava/lang/String;)V
    public static void setSystemUIVisibilityFlags(int a0) {  }  // (I)V
    public static String InputString(String a0, String a1) { return a1; }  // (Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
    public static int ShowQuestion(String a0) { return 0; }  // (Ljava/lang/String;)I
    public static void ShowMessageAsync(String a0, int a1) { toast(a0); }  // (Ljava/lang/String;I)V
    public static void InputStringAsync(String a0, String a1, int a2) {  }  // (Ljava/lang/String;Ljava/lang/String;I)V
    public static void ShowQuestionAsync(String a0, int a1) {  }  // (Ljava/lang/String;I)V
    public static void ShowLogin(String a0, String a1, int a2) {  }  // (Ljava/lang/String;Ljava/lang/String;I)V
    public static void RestrictOrientation(boolean a0, boolean a1, boolean a2, boolean a3, boolean a4) {  }  // (ZZZZZ)V
    public static boolean isNetworkConnected() { return false; }  // ()Z
    public static int CheckPermission(String a0) { return 0; }  // (Ljava/lang/String;)I
    public static void RequestPermission(String a0) {  }  // (Ljava/lang/String;)V
    public static void powersaveEnable(boolean a0) {  }  // (Z)V
    public static void MoveTaskToBack() {  }  // ()V
    public static void analyticsEvent(String a0) { }  // (Ljava/lang/String;)V
    public static void analyticsEventExt(String a0, String[] a1) { }  // (Ljava/lang/String;[Ljava/lang/String;)V
    public static void cloudStringSave(String a0, String a1, int a2) {  }  // (Ljava/lang/String;Ljava/lang/String;I)V
    public static void cloudSynchronise(int a0) {  }  // (I)V
    public static void DumpUsedMemory() {  }  // ()V
    public static void SetLaunchedFromPlayer(String a0, boolean a1) {  }  // (Ljava/lang/String;Z)V
    public static int UsingGL2() { return 1; }  // ()I
    public static void PushLocalNotification(float a0, String a1, String a2, String a3) {  }  // (FLjava/lang/String;Ljava/lang/String;Ljava/lang/String;)V
    public static int PushGetLocalNotification(int a0, int a1) { return 0; }  // (II)I
    public static int PushCancelLocalNotification(int a0) { return 0; }  // (I)I
    public static String GetUDID() { return "thesoim.gungodz"; }  // ()Ljava/lang/String;
    public static void WaitForVsync() {  }  // ()V
    public static int HasVsyncHandler() { return 0; }  // ()I
    public static void VirtualKeyboardToggle(boolean a0, int a1, int a2, int a3, boolean a4, int[] a5) {  }  // (ZIIIZ[I)V
    public static boolean VirtualKeyboardGetStatus() { return false; }  // ()Z
    public static int VirtualKeyboardGetHeight() { return 0; }  // ()I
    public static void OnKeyboardStringSet(int[] a0) {  }  // ([I)V
    public static void EnumerateGamepadDevices() {  }  // ()V
}
