package com.papanotes.capture;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.*;

public class RecordTileService extends TileService {
    @Override public void onStartListening() { super.onStartListening(); getQsTile().setState(Tile.STATE_ACTIVE); getQsTile().setLabel("Papa Record"); getQsTile().updateTile(); }
    @Override public void onClick() {
        super.onClick();
        State.log(this, "Quick Settings tapped; locked=" + State.locked(this));
        Intent i = new Intent(this, CaptureActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("source", "quick-settings");
        startActivityAndCollapse(PendingIntent.getActivity(this, 8, i, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE));
    }
}
