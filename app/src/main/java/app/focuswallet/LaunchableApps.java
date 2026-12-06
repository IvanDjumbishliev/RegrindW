package app.focuswallet;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.provider.Settings;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class LaunchableApps {
    record App(String packageName, String label, ResolveInfo info) {
        Drawable icon(PackageManager manager) {
            return info.loadIcon(manager);
        }
    }

    static List<App> list(Context context) {
        PackageManager manager = context.getPackageManager();
        Set<String> seen = protectedPackages(context);
        List<App> apps = new ArrayList<>();
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (ResolveInfo activity : manager.queryIntentActivities(launcher, 0)) {
            String name = activity.activityInfo.packageName;
            if (seen.add(name)) apps.add(new App(name, activity.loadLabel(manager).toString(), activity));
        }
        Collator order = Collator.getInstance();
        apps.sort((first, second) -> order.compare(first.label(), second.label()));
        return apps;
    }

    static Set<String> protectedPackages(Context context) {
        Set<String> packages = new HashSet<>();
        packages.add(context.getPackageName());
        packages.add("android");
        packages.add("com.android.systemui");
        packages.add("com.android.settings");
        packages.add("com.android.phone");
        packages.add("com.android.server.telecom");
        packages.add("com.android.emergency");
        packages.add("com.android.packageinstaller");
        packages.add("com.google.android.packageinstaller");
        packages.add("com.android.permissioncontroller");
        packages.add("com.google.android.permissioncontroller");
        PackageManager manager = context.getPackageManager();
        addHandlers(packages, manager, new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME));
        addHandlers(packages, manager, new Intent(Intent.ACTION_DIAL, Uri.parse("tel:")));
        addHandlers(packages, manager, new Intent(Settings.ACTION_SETTINGS));
        return packages;
    }

    private static void addHandlers(Set<String> packages, PackageManager manager, Intent intent) {
        for (ResolveInfo activity : manager.queryIntentActivities(intent, 0)) {
            packages.add(activity.activityInfo.packageName);
        }
    }
}
