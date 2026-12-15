package com.custom.pixelblur;

import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Build;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.PopupWindow;

import java.lang.reflect.Method;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

public class PixelBlurHook implements IXposedHookLoadPackage {

    private static final String TAG = "PixelBlur: ";
    private static final int VOLUME_BLUR_RADIUS = 55;
    private static final int DIALOG_BLUR_RADIUS = 50;
    private static final int DIALOG_BLUR_BEHIND_RADIUS = 35;
    private static final int POPUP_BLUR_RADIUS = 45;
    private static final int KEYGUARD_NOTIF_BLUR_RADIUS = 45;
    private static final int KEYGUARD_NOTIF_ALPHA = 178; // ~70% opacity

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam lpparam) {
        if ("com.android.systemui".equals(lpparam.packageName)) {
            hookVolumeDialog(lpparam.classLoader);
            hookLockscreenNotifications(lpparam.classLoader);
        }
        // Applies native blur to dialogs and popup menus in every scoped package
        // (SystemUI, Package Installer, Permission Controller, Settings, or any app you tick)
        hookAllDialogsAndPopups();
    }

    private void hookVolumeDialog(ClassLoader cl) {
        try {
            Class<?> volumeDialogClass = XposedHelpers.findClass(
                    "com.android.systemui.volume.VolumeDialogImpl", cl);

            XposedBridge.hookAllMethods(volumeDialogClass, "initDialog", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Window window = (Window) XposedHelpers.getObjectField(param.thisObject, "mWindow");
                        View dialogView = (View) XposedHelpers.getObjectField(param.thisObject, "mDialogView");
                        Context ctx = (Context) XposedHelpers.getObjectField(param.thisObject, "mContext");
                        if (window == null || ctx == null) return;

                        applyWindowBlur(window, ctx, VOLUME_BLUR_RADIUS, 0, true);
                        if (dialogView != null) {
                            dialogView.setBackground(createTranslucentPill(ctx, 28f, 0xA8));
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + "VolumeDialog init error: " + t.getMessage());
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "VolumeDialogImpl not found: " + t.getMessage());
        }
    }

    private void hookLockscreenNotifications(ClassLoader cl) {
        try {
            Class<?> rowClass = XposedHelpers.findClass(
                    "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow", cl);

            XposedBridge.hookAllMethods(rowClass, "setOnKeyguard", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        boolean onKeyguard = (boolean) param.args[0];
                        View row = (View) param.thisObject;
                        View bgView = (View) XposedHelpers.getObjectField(row, "mBackgroundNormal");
                        if (bgView == null) return;

                        if (onKeyguard) {
                            Drawable bg = bgView.getBackground();
                            if (bg != null) {
                                bg.mutate().setAlpha(KEYGUARD_NOTIF_ALPHA);
                            }
                            applyViewBackgroundBlur(bgView, KEYGUARD_NOTIF_BLUR_RADIUS, 24f);
                        } else {
                            Drawable bg = bgView.getBackground();
                            if (bg != null) {
                                bg.mutate().setAlpha(255);
                            }
                        }
                    } catch (Throwable t) {
                        XposedBridge.log(TAG + "Keyguard notif hook error: " + t.getMessage());
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "ExpandableNotificationRow not found: " + t.getMessage());
        }
    }

    private void hookAllDialogsAndPopups() {
        // 1. All Dialogs (Volume expanded panel, Power menu, QS dialogs, Package Installer, Permission dialogs, AlertDialogs)
        try {
            XposedBridge.hookAllMethods(Dialog.class, "show", new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        Dialog dialog = (Dialog) param.thisObject;
                        Window window = dialog.getWindow();
                        if (window != null) {
                            applyWindowBlur(window, dialog.getContext(),
                                    DIALOG_BLUR_RADIUS, DIALOG_BLUR_BEHIND_RADIUS, true);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable t) {
            XposedBridge.log(TAG + "Dialog hook error: " + t.getMessage());
        }

        // 2. PopupWindows (3-dot menus, dropdowns, overflow popups)
        try {
            XC_MethodHook popupHook = new XC_MethodHook() {
                @Override
                protected void afterHookedMethod(MethodHookParam param) {
                    try {
                        PopupWindow pw = (PopupWindow) param.thisObject;
                        View content = pw.getContentView();
                        if (content == null) return;
                        View root = content.getRootView();
                        if (root != null) {
                            applyViewBackgroundBlur(root, POPUP_BLUR_RADIUS, 16f);
                        }
                    } catch (Throwable ignored) {
                    }
                }
            };
            XposedBridge.hookAllMethods(PopupWindow.class, "showAtLocation", popupHook);
            XposedBridge.hookAllMethods(PopupWindow.class, "showAsDropDown", popupHook);
        } catch (Throwable t) {
            XposedBridge.log(TAG + "PopupWindow hook error: " + t.getMessage());
        }
    }

    private static void applyWindowBlur(Window window, Context ctx,
                                        int bgBlurRadius, int blurBehindRadius,
                                        boolean replaceBackground) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;

        WindowManager.LayoutParams lp = window.getAttributes();
        lp.format = PixelFormat.TRANSLUCENT;
        if (blurBehindRadius > 0) {
            window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);
            lp.setBlurBehindRadius(blurBehindRadius);
        }
        window.setAttributes(lp);
        window.setBackgroundBlurRadius(bgBlurRadius);

        if (replaceBackground) {
            window.setBackgroundDrawable(createTranslucentPill(ctx, 24f, 0xB8));
        }
    }

    private static void applyViewBackgroundBlur(View view, int blurRadius, float cornerDp) {
        try {
            Object viewRootImpl = XposedHelpers.callMethod(view, "getViewRootImpl");
            if (viewRootImpl == null) return;

            Method createBlur = viewRootImpl.getClass().getMethod("createBackgroundBlurDrawable");
            Drawable blurDrawable = (Drawable) createBlur.invoke(viewRootImpl);
            if (blurDrawable == null) return;

            XposedHelpers.callMethod(blurDrawable, "setBlurRadius", blurRadius);
            float px = cornerDp * view.getResources().getDisplayMetrics().density;
            XposedHelpers.callMethod(blurDrawable, "setCornerRadius", px);

            Drawable current = view.getBackground();
            if (current == null) {
                Drawable tint = createTranslucentPill(view.getContext(), cornerDp, 0xB0);
                view.setBackground(new LayerDrawable(new Drawable[]{blurDrawable, tint}));
            } else if (!(current instanceof LayerDrawable)) {
                current.mutate().setAlpha(190);
                view.setBackground(new LayerDrawable(new Drawable[]{blurDrawable, current}));
            }
        } catch (Throwable ignored) {
        }
    }

    private static GradientDrawable createTranslucentPill(Context ctx, float cornerDp, int alpha) {
        boolean isDark = (ctx.getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        int baseColor = isDark
                ? Color.argb(alpha, 28, 28, 30)
                : Color.argb(alpha, 242, 242, 247);

        GradientDrawable gd = new GradientDrawable();
        gd.setColor(baseColor);
        gd.setCornerRadius(cornerDp * ctx.getResources().getDisplayMetrics().density);
        return gd;
    }
}
