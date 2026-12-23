package com.hezric.headphonebadge;
import android.content.Context;
import com.hezric.sill.Settings;

/** Shell-facing managed settings entry point; the manifest gates callers with DUMP. */
public final class ConfigBroadcast extends com.hezric.sill.ConfigBroadcast {
    public ConfigBroadcast(){}

    @Override protected Settings settings(Context context){
        return Earshot.settings(context);
    }
}
