// Copyright 2012, 2018, Mark Nelson. All rights reserved.

package com.samuiinteractive.ati;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

public class HandleURL extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        Intent startIntent = new Intent(this, Start.class);
        startIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);

        Uri data = getIntent() != null ? getIntent().getData() : null;
        if (data != null) {
            String address = data.toString().replace("http://offline.accesstoinsight.org", "file://");
            startIntent.putExtra(Start.EXTRA_URL, address);
        }

        startActivity(startIntent);
        finish();
    }
}
