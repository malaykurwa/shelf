package dev.malay.shelf;

import android.content.Context;
import android.util.Log;
import android.util.TypedValue;

final class U {
    private U() {}

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static float sp(Context c, float v) {
        return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, c.getResources().getDisplayMetrics());
    }

    /** A failure Shelf carries on from: logged, so a problem on a phone can still be traced. */
    static void warn(Throwable t) {
        Log.w("Shelf", t);
    }

}
