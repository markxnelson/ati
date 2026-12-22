// Copyright 2012, 2018, Mark Nelson. All rights reserved.

package com.samuiinteractive.ati;

import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.divider.MaterialDividerItemDecoration;
import com.google.android.material.snackbar.Snackbar;

import java.util.ArrayList;
import java.util.List;

public class Bookmarks extends AppCompatActivity {

    private RecyclerView bookmarksList;
    private View emptyState;
    private View contentRoot;
    private BookmarkAdapter adapter;
    private final List<BookmarkPojo> bookmarks = new ArrayList<>();

    @Override
    public void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.bookmarks);

        AppBarLayout appBar = findViewById(R.id.app_bar);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        contentRoot = findViewById(R.id.bookmarks_content);
        bookmarksList = findViewById(R.id.bookmarks_list);
        emptyState = findViewById(R.id.empty_state);

        toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());

        final int listBaseBottomPadding = bookmarksList.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.bookmarks_root), (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            appBar.setPadding(bars.left, bars.top, bars.right, 0);
            bookmarksList.setPadding(
                    bars.left,
                    bookmarksList.getPaddingTop(),
                    bars.right,
                    listBaseBottomPadding + bars.bottom);
            emptyState.setPadding(bars.left, 0, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        bookmarksList.setLayoutManager(layoutManager);
        MaterialDividerItemDecoration divider =
                new MaterialDividerItemDecoration(this, layoutManager.getOrientation());
        divider.setLastItemDecorated(false);
        bookmarksList.addItemDecoration(divider);

        adapter = new BookmarkAdapter(bookmarks, this::openBookmark, this::confirmDeleteBookmark);
        bookmarksList.setAdapter(adapter);

        loadBookmarks();
    }

    private void loadBookmarks() {
        bookmarks.clear();

        String[] columns = {
                "rowid",
                BookmarkOpenHelper.TITLE_COLUMN_NAME,
                BookmarkOpenHelper.URL_COLUMN_NAME
        };

        try (BookmarkOpenHelper openHelper = new BookmarkOpenHelper(this);
             SQLiteDatabase db = openHelper.getReadableDatabase();
             Cursor cursor = db.query(
                     BookmarkOpenHelper.BOOKMARKS_TABLE_NAME,
                     columns,
                     null, null, null, null,
                     "rowid DESC")) {

            int idCol = cursor.getColumnIndexOrThrow("rowid");
            int titleCol = cursor.getColumnIndexOrThrow(BookmarkOpenHelper.TITLE_COLUMN_NAME);
            int urlCol = cursor.getColumnIndexOrThrow(BookmarkOpenHelper.URL_COLUMN_NAME);

            while (cursor.moveToNext()) {
                BookmarkPojo item = new BookmarkPojo();
                item.setId(cursor.getLong(idCol));
                item.setTitle(cursor.getString(titleCol));
                item.setUrl(cursor.getString(urlCol));
                bookmarks.add(item);
            }
        }

        adapter.notifyDataSetChanged();
        updateEmptyState();
    }

    private void updateEmptyState() {
        boolean isEmpty = bookmarks.isEmpty();
        bookmarksList.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        emptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
    }

    private void openBookmark(BookmarkPojo bookmark) {
        Intent result = new Intent();
        result.putExtra(Start.EXTRA_URL, bookmark.getUrl());
        if (getCallingActivity() != null) {
            setResult(RESULT_OK, result);
        } else {
            Intent startIntent = new Intent(this, Start.class);
            startIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startIntent.putExtra(Start.EXTRA_URL, bookmark.getUrl());
            startActivity(startIntent);
        }
        finish();
    }

    private void confirmDeleteBookmark(BookmarkPojo bookmark) {
        String displayTitle = bookmark.getTitle() != null ? bookmark.getTitle() : "";
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.delete_bookmark_title)
                .setMessage(getString(R.string.delete_bookmark_message, displayTitle))
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete, (dialog, which) -> {
                    deleteBookmark(bookmark.getId());
                    int index = bookmarks.indexOf(bookmark);
                    if (index >= 0) {
                        bookmarks.remove(index);
                        adapter.notifyItemRemoved(index);
                    }
                    updateEmptyState();
                    Snackbar.make(contentRoot, R.string.bookmark_deleted, Snackbar.LENGTH_SHORT).show();
                })
                .show();
    }

    private void deleteBookmark(long rowId) {
        try (BookmarkOpenHelper openHelper = new BookmarkOpenHelper(this);
             SQLiteDatabase db = openHelper.getWritableDatabase()) {
            db.delete(
                    BookmarkOpenHelper.BOOKMARKS_TABLE_NAME,
                    "rowid = ?",
                    new String[]{String.valueOf(rowId)});
        }
    }

    private interface OnBookmarkActionListener {
        void onAction(BookmarkPojo bookmark);
    }

    private static class BookmarkAdapter extends RecyclerView.Adapter<BookmarkAdapter.ViewHolder> {

        private final List<BookmarkPojo> items;
        private final OnBookmarkActionListener onClick;
        private final OnBookmarkActionListener onDelete;

        BookmarkAdapter(
                List<BookmarkPojo> items,
                OnBookmarkActionListener onClick,
                OnBookmarkActionListener onDelete) {
            this.items = items;
            this.onClick = onClick;
            this.onDelete = onDelete;
        }

        @NonNull
        @Override
        public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View view = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_bookmark, parent, false);
            return new ViewHolder(view);
        }

        @Override
        public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
            BookmarkPojo item = items.get(position);
            holder.titleView.setText(item.getTitle());
            holder.pathView.setText(Start.formatDisplayPath(item.getUrl()));
            holder.itemView.setOnClickListener(v -> onClick.onAction(item));
            holder.itemView.setOnLongClickListener(v -> {
                onDelete.onAction(item);
                return true;
            });
            holder.deleteButton.setOnClickListener(v -> onDelete.onAction(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class ViewHolder extends RecyclerView.ViewHolder {
            final TextView titleView;
            final TextView pathView;
            final ImageButton deleteButton;

            ViewHolder(@NonNull View itemView) {
                super(itemView);
                titleView = itemView.findViewById(R.id.bookmark_title);
                pathView = itemView.findViewById(R.id.bookmark_path);
                deleteButton = itemView.findViewById(R.id.bookmark_delete);
            }
        }
    }
}
