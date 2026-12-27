package dev.malay.shelf;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * An app reporting its own unread count, for {@link DotService}. Apps look this up in the manifest to
 * see whether the home screen takes counts at all, but most then send without naming a package, which
 * Android delivers only to a receiver registered while running. So DotService registers one too.
 */
public final class BadgeReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (DotService.REPORT_ACTIONS.contains(i.getAction())) DotService.reported(c, i);
    }
}
