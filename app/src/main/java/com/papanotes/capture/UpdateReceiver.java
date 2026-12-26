package com.papanotes.capture;

import android.content.*;

/** Remove the retired persistent capture notification after updating. */
public class UpdateReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction())) RecordNotification.hide(c);
    }
}
