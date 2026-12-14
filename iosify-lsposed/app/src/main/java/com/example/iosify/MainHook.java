package com.example.iosify;

import android.content.res.XResources;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import android.widget.TextView;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.IXposedHookZygoteInit;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import de.robv.android.xposed.callbacks.XC_LoadPackage.LoadPackageParam;

public class MainHook implements IXposedHookZygoteInit, IXposedHookLoadPackage {

    private static final Set<String> LAUNCHERS = new HashSet<>(Arrays.asList(
            "com.android.launcher3",
            "com.google.android.apps.nexuslauncher"));

    // iOS-style superellipse ("squircle") in a 100x100 viewport.
    private static final String SQUIRCLE =
            "M50,0 C85,0 100,15 100,50 C100,85 85,100 50,100 C15,100 0,85 0,50 C0,15 15,0 50,0 Z";

    /** Replace the adaptive-icon mask system-wide so launcher icons become squircles. */
    @Override
    public void initZygote(StartupParam startupParam) {
        try {
            XResources.setSystemWideReplacement("android", "string", "config_icon_mask", SQUIRCLE);
        } catch (Throwable t) {
            XposedBridge.log("iOSify: icon mask failed: " + t);
        }
    }

    @Override
    public void handleLoadPackage(LoadPackageParam lpparam) {
        if (!LAUNCHERS.contains(lpparam.packageName)) return;
        safe("dock", () -> hookDock(lpparam));
        safe("labels", () -> hookLabels(lpparam));
    }

    /** Translucent rounded "glass" dock. */
    private void hookDock(LoadPackageParam lp) {
        Class<?> hotseat = XposedHelpers.findClass("com.android.launcher3.Hotseat", lp.classLoader);
        XposedBridge.hookAllConstructors(hotseat, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                View v = (View) p.thisObject;
                float d = v.getResources().getDisplayMetrics().density;
                GradientDrawable g = new GradientDrawable();
                g.setColor(0x38FFFFFF);               // ~22% white
                g.setCornerRadius(34 * d);
                g.setStroke(Math.max(1, (int) d), 0x66FFFFFF); // thin highlight edge
                v.setBackground(g);
            }
        });
    }

    /** Flat white labels without the Material drop-shadow. */
    private void hookLabels(LoadPackageParam lp) {
        Class<?> btv = XposedHelpers.findClass("com.android.launcher3.BubbleTextView", lp.classLoader);
        XposedBridge.hookAllConstructors(btv, new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam p) {
                TextView t = (TextView) p.thisObject;
                t.setShadowLayer(0, 0, 0, 0);
                t.setTypeface(android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL));
            }
        });
    }

    private interface Block { void run() throws Throwable; }

    private static void safe(String name, Block b) {
        try { b.run(); } catch (Throwable t) { XposedBridge.log("iOSify: " + name + " hook failed: " + t); }
    }
}
