package dev.malay.shelf;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertSame;

import android.content.Context;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.time.Duration;

/** Apps.reload() keeps an app's drawn icon only while nothing it was drawn from has changed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class AppsReloadTest {
    private final Context c = RuntimeEnvironment.getApplication();
    private ApplicationInfo x;
    private Apps apps;
    private AppKey key, other;

    @Before
    public void twoApps() throws Exception {
        add("com.other");
        x = add("com.x");
        apps = new Apps(c);
        apps.reload();
        assertEquals(2, apps.list.size());
        other = apps.list.get(0).key;
        key = apps.list.get(1).key;
    }

    @Test
    public void unchangedAppIsKeptEvenWhenHidden() {
        Apps.App first = apps.get(key);
        apps.reload();
        assertSame(first, apps.get(key));
        apps.hide(key);
        apps.reload();
        assertSame(first, apps.hiddenList.get(0));
    }

    @Test
    public void newBuildCategoryOrThemeIsDrawnAgain() {
        Apps.App was = apps.get(key);
        x.sourceDir = "/data/app/b/base.apk";
        was = assertRedrawn(was);
        x.category = ApplicationInfo.CATEGORY_NEWS;
        was = assertRedrawn(was);
        apps.themed = true;
        was = assertRedrawn(was);
        x.sourceDir = null; // nothing to tell builds apart by
        was = assertRedrawn(was);
        assertRedrawn(was);
    }

    @Test
    public void packageEventRedrawsThatAppOnceItSettles() throws Exception {
        apps.listen(new Apps.Listener() {
            @Override public void onChanged() { apps.reload(); }
            @Override public void onRemoved(String pkg, long user) { apps.reload(); }
            @Override public void onShortcuts(String pkg) {}
        }, new Handler(Looper.getMainLooper()));
        Field f = Apps.class.getDeclaredField("callback");
        f.setAccessible(true);
        LauncherApps.Callback events = (LauncherApps.Callback) f.get(apps);
        Apps.App untouched = apps.get(other);

        events.onPackageChanged("com.x", Process.myUserHandle());
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200));
        Apps.App early = assertRedrawn(apps.get(key)); // a reload for another reason, inside the wait
        Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(300));
        Apps.App settled = apps.get(key);
        assertNotSame("that reload did not use the mark up", early, settled);
        assertSame("other apps are kept", untouched, apps.get(other));
        apps.reload();
        assertSame("the mark is used up now", settled, apps.get(key));
        apps.stopListening();
    }

    private Apps.App assertRedrawn(Apps.App was) {
        apps.reload();
        assertNotSame(was, apps.get(key));
        return apps.get(key);
    }

    /** Installs an app with one launcher activity. Its launcher info has no public constructor. */
    private ApplicationInfo add(String pkg) throws Exception {
        PackageInfo p = new PackageInfo();
        p.packageName = pkg;
        ApplicationInfo ai = p.applicationInfo = new ApplicationInfo();
        ai.packageName = pkg;
        ai.sourceDir = "/data/app/a/base.apk";
        ActivityInfo act = new ActivityInfo();
        act.packageName = pkg;
        act.name = pkg + ".Main";
        act.applicationInfo = ai;
        act.nonLocalizedLabel = pkg;
        p.activities = new ActivityInfo[]{act};
        Shadows.shadowOf(c.getPackageManager()).installPackage(p);
        Constructor<?> make = null;
        for (Constructor<?> k : Class.forName("android.content.pm.LauncherActivityInfoInternal").getDeclaredConstructors()) {
            if (k.getParameterCount() >= 3) make = k;
        }
        make.setAccessible(true);
        Object states = Class.forName("android.content.pm.IncrementalStatesInfo")
                .getConstructor(boolean.class, float.class, long.class).newInstance(false, 1f, 0L);
        Object internal = make.newInstance(act, states, Process.myUserHandle());
        Constructor<LauncherActivityInfo> wrap =
                LauncherActivityInfo.class.getDeclaredConstructor(Context.class, internal.getClass());
        wrap.setAccessible(true);
        LauncherApps la = c.getSystemService(LauncherApps.class);
        Shadows.shadowOf(la).addActivity(Process.myUserHandle(), wrap.newInstance(c, internal));
        return ai;
    }
}
