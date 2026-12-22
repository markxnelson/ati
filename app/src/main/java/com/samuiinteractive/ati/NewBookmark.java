// Copyright 2012, 2018, Mark Nelson. All rights reserved.

package com.samuiinteractive.ati;

import android.content.ContentValues;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

public class NewBookmark extends AppCompatActivity {

    private String requestedUrl = "";
    private TextInputLayout titleLayout;
    private TextInputEditText titleInput;

    @Override
    public void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.newbookmark);

        AppBarLayout appBar = findViewById(R.id.app_bar);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        View form = findViewById(R.id.newbookmark_form);
        titleLayout = findViewById(R.id.title_input_layout);
        titleInput = findViewById(R.id.editText2);
        TextView urlPreview = findViewById(R.id.editText1);
        MaterialButton saveButton = findViewById(R.id.button1);
        MaterialButton cancelButton = findViewById(R.id.cancel_button);

        toolbar.setNavigationOnClickListener(v -> finish());
        cancelButton.setOnClickListener(v -> finish());

        final int basePadding = form.getPaddingLeft();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.newbookmark), (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            appBar.setPadding(bars.left, bars.top, bars.right, 0);
            form.setPadding(
                    basePadding + bars.left,
                    basePadding,
                    basePadding + bars.right,
                    basePadding + bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        Bundle extras = getIntent() != null ? getIntent().getExtras() : null;
        if (extras != null) {
            String url = extras.getString("url");
            if (!TextUtils.isEmpty(url)) {
                requestedUrl = url;
                urlPreview.setText(Start.formatDisplayPath(url));
            }
            String title = extras.getString("title");
            if (!TextUtils.isEmpty(title)) {
                titleInput.setText(title);
                titleInput.setSelection(title.length());
            }
        }

        saveButton.setOnClickListener(v -> saveBookmark());
    }

    private void saveBookmark() {
        String title = titleInput.getText() != null ? titleInput.getText().toString().trim() : "";
        if (TextUtils.isEmpty(title)) {
            titleLayout.setError(getString(R.string.bookmark_name_required));
            return;
        }
        BookmarkPojo newBookmark = new BookmarkPojo();
        newBookmark.setTitle(title);
        newBookmark.setUrl(requestedUrl);
        insertBookmark(newBookmark);
        finish();
    }

    public void insertBookmark(BookmarkPojo bookmarkPojo) {
        try (BookmarkOpenHelper dbHelper = new BookmarkOpenHelper(this);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
            ContentValues contentValues = new ContentValues();
            contentValues.put(BookmarkOpenHelper.TITLE_COLUMN_NAME, bookmarkPojo.getTitle());
            contentValues.put(BookmarkOpenHelper.URL_COLUMN_NAME, bookmarkPojo.getUrl());
            db.insert(BookmarkOpenHelper.BOOKMARKS_TABLE_NAME, null, contentValues);
        }
    }
}
