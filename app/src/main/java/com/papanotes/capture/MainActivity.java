package com.papanotes.capture;

import android.content.Intent;
import android.os.Bundle;

/** Normal launches open the notebook; locked launches retain the recording entry point. */
public class MainActivity extends CaptureActivity {
    @Override public void onCreate(Bundle state) {
        if (!State.locked(this) && !"com.papanotes.capture.RECORD_NOTE".equals(getIntent().getAction())) {
            super.onCreate(state);
            startActivity(new Intent(this, NotebookActivity.class));
            finish();
        } else super.onCreate(state);
    }
}
