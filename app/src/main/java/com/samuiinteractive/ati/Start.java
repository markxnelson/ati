// Copyright 2012, 2018, Mark Nelson. All rights reserved.

package com.samuiinteractive.ati;

import java.util.Random;

import android.annotation.SuppressLint;
import android.content.ContentValues;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.text.Html;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuInflater;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.webkit.WebSettingsCompat;
import androidx.webkit.WebViewFeature;

import com.google.android.material.appbar.AppBarLayout;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.slider.Slider;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;


public class Start extends AppCompatActivity {

    public static final String EXTRA_URL = "url";
    private static final String HOME_URL = "file:///android_asset/index.html";
    private static final String ASSET_PREFIX = "file:///android_asset/";
    private static final String PREFS_NAME = "ati_prefs";
    private static final String KEY_TEXT_ZOOM = "text_zoom";
    private static final String STATE_CURRENT_URL = "current_url";
    private static final int DEFAULT_TEXT_ZOOM = 100;
    private static final int MIN_TEXT_ZOOM = 75;
    private static final int MAX_TEXT_ZOOM = 200;

    WebView mWebView;
    private View webViewContainer;
    private final Random rand = new Random();
    private OnBackPressedCallback webViewBackCallback;
    private ScaleGestureDetector scaleGestureDetector;
    private float pinchTextZoom = DEFAULT_TEXT_ZOOM;
    private boolean isPinching = false;

    private final ActivityResultLauncher<Intent> bookmarksLauncher =
            registerForActivityResult(new ActivityResultContracts.StartActivityForResult(), result -> {
                if (result.getResultCode() == RESULT_OK && result.getData() != null) {
                    String selectedUrl = result.getData().getStringExtra(EXTRA_URL);
                    if (!TextUtils.isEmpty(selectedUrl) && mWebView != null) {
                        mWebView.loadUrl(selectedUrl);
                    }
                }
            });

    @Override
    public void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);

        AppBarLayout appBar = findViewById(R.id.app_bar);
        MaterialToolbar toolbar = findViewById(R.id.toolbar);
        webViewContainer = findViewById(R.id.webview_container);
        mWebView = findViewById(R.id.webview);

        setSupportActionBar(toolbar);

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main_root), (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            appBar.setPadding(bars.left, bars.top, bars.right, 0);
            webViewContainer.setPadding(bars.left, 0, bars.right, bars.bottom);
            return WindowInsetsCompat.CONSUMED;
        });

        configureWebView();

        webViewBackCallback = new OnBackPressedCallback(false) {
            @Override
            public void handleOnBackPressed() {
                if (mWebView.canGoBack()) {
                    mWebView.goBack();
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, webViewBackCallback);

        String initialUrl = HOME_URL;
        if (savedInstanceState != null) {
            String restoredUrl = savedInstanceState.getString(STATE_CURRENT_URL);
            if (!TextUtils.isEmpty(restoredUrl)) {
                initialUrl = restoredUrl;
            }
        } else {
            String requestedUrl = extractUrlFromIntent(getIntent());
            if (!TextUtils.isEmpty(requestedUrl)) {
                initialUrl = requestedUrl;
            }
        }

        mWebView.loadUrl(initialUrl);
    }

    @Override
    protected void onNewIntent(@NonNull Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String requestedUrl = extractUrlFromIntent(intent);
        if (!TextUtils.isEmpty(requestedUrl) && mWebView != null) {
            mWebView.loadUrl(requestedUrl);
        }
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        if (mWebView != null && !TextUtils.isEmpty(mWebView.getUrl())) {
            outState.putString(STATE_CURRENT_URL, mWebView.getUrl());
        }
    }

    private String extractUrlFromIntent(Intent intent) {
        if (intent == null) {
            return null;
        }
        return intent.getStringExtra(EXTRA_URL);
    }

    @SuppressLint("ClickableViewAccessibility")
    private void configureWebView() {
        int savedZoom = getSavedTextZoom();
        pinchTextZoom = savedZoom;

        WebSettings settings = mWebView.getSettings();
        settings.setSupportZoom(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);
        settings.setTextZoom(savedZoom);

        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            WebSettingsCompat.setAlgorithmicDarkeningAllowed(settings, true);
        }

        scaleGestureDetector = new ScaleGestureDetector(
                this,
                new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                    @Override
                    public boolean onScaleBegin(@NonNull ScaleGestureDetector detector) {
                        isPinching = true;
                        pinchTextZoom = mWebView.getSettings().getTextZoom();
                        return true;
                    }

                    @Override
                    public boolean onScale(@NonNull ScaleGestureDetector detector) {
                        float nextZoom = Math.max(
                                MIN_TEXT_ZOOM,
                                Math.min(MAX_TEXT_ZOOM, pinchTextZoom * detector.getScaleFactor()));
                        int prevInt = Math.round(pinchTextZoom);
                        int nextInt = Math.round(nextZoom);
                        pinchTextZoom = nextZoom;
                        if (nextInt != prevInt) {
                            mWebView.getSettings().setTextZoom(nextInt);
                        }
                        return true;
                    }

                    @Override
                    public void onScaleEnd(@NonNull ScaleGestureDetector detector) {
                        int finalZoom = Math.max(
                                MIN_TEXT_ZOOM,
                                Math.min(MAX_TEXT_ZOOM, Math.round(pinchTextZoom)));
                        mWebView.getSettings().setTextZoom(finalZoom);
                        saveTextZoom(finalZoom);
                    }
                });
        scaleGestureDetector.setQuickScaleEnabled(false);

        mWebView.setOnTouchListener((v, event) -> {
            scaleGestureDetector.onTouchEvent(event);
            int action = event.getActionMasked();
            if (event.getPointerCount() > 1 || isPinching) {
                if (action == MotionEvent.ACTION_POINTER_DOWN && !isPinching) {
                    isPinching = true;
                    MotionEvent cancel = MotionEvent.obtain(event);
                    cancel.setAction(MotionEvent.ACTION_CANCEL);
                    v.onTouchEvent(cancel);
                    cancel.recycle();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    isPinching = false;
                }
                return true;
            }
            return false;
        });

        mWebView.setWebViewClient(new WebClient());
    }

    private int getSavedTextZoom() {
        SharedPreferences prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        int zoom = prefs.getInt(KEY_TEXT_ZOOM, DEFAULT_TEXT_ZOOM);
        return Math.max(MIN_TEXT_ZOOM, Math.min(MAX_TEXT_ZOOM, zoom));
    }

    private void saveTextZoom(int zoom) {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
                .edit()
                .putInt(KEY_TEXT_ZOOM, zoom)
                .apply();
    }

    private void updateBackCallback() {
        if (webViewBackCallback != null && mWebView != null) {
            webViewBackCallback.setEnabled(mWebView.canGoBack());
        }
    }

    private class WebClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return false;
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            super.onPageFinished(view, url);
            updateBackCallback();
        }

        @Override
        public void doUpdateVisitedHistory(WebView view, String url, boolean isReload) {
            super.doUpdateVisitedHistory(view, url, isReload);
            updateBackCallback();
        }
    }

    private void shareCurrentPage() {
        String currentUrl = mWebView.getUrl();
        if (TextUtils.isEmpty(currentUrl)) {
            currentUrl = HOME_URL;
        }

        String offlineLink = currentUrl.replace("file://", "http://offline.accesstoinsight.org");
        String htmlBody = "Please <a href=\"" + offlineLink + "\">click here</a> to open the document in ATI."
                + "  If you get a popup asking which application to use, please choose ATI."
                + "  Please note that you must have <a href=\"https://play.google.com/store/apps/details?id=com.samuiinteractive.ati\">ATI</a> installed,"
                + " and this link will only work with the Android version of ATI.";

        Intent sendIntent = new Intent(Intent.ACTION_SEND);
        sendIntent.putExtra(Intent.EXTRA_SUBJECT, "I want to share this document from ATI with you");
        sendIntent.putExtra(Intent.EXTRA_TEXT, Html.fromHtml(htmlBody, Html.FROM_HTML_MODE_LEGACY));
        sendIntent.setType("text/html");

        startActivity(Intent.createChooser(sendIntent, getString(R.string.share_chooser_title)));
    }

    private void showAddBookmarkDialog() {
        String currentUrl = mWebView.getUrl();
        if (TextUtils.isEmpty(currentUrl)) {
            currentUrl = HOME_URL;
        }
        String currentTitle = mWebView.getTitle();
        if (TextUtils.isEmpty(currentTitle)) {
            currentTitle = formatDisplayPath(currentUrl);
        }

        View dialogView = getLayoutInflater().inflate(R.layout.dialog_add_bookmark, null);
        TextInputLayout titleLayout = dialogView.findViewById(R.id.bookmark_title_layout);
        TextInputEditText titleInput = dialogView.findViewById(R.id.bookmark_title_input);
        TextView urlPreview = dialogView.findViewById(R.id.bookmark_url_preview);

        titleInput.setText(currentTitle);
        titleInput.setSelection(currentTitle.length());
        urlPreview.setText(formatDisplayPath(currentUrl));

        final String urlToSave = currentUrl;
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.newbookmark)
                .setView(dialogView)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.save, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String title = titleInput.getText() != null ? titleInput.getText().toString().trim() : "";
            if (TextUtils.isEmpty(title)) {
                titleLayout.setError(getString(R.string.bookmark_name_required));
                return;
            }
            insertBookmark(title, urlToSave);
            dialog.dismiss();
            Snackbar.make(webViewContainer, R.string.bookmark_saved, Snackbar.LENGTH_SHORT).show();
        }));

        dialog.show();
    }

    private void insertBookmark(String title, String url) {
        try (BookmarkOpenHelper dbHelper = new BookmarkOpenHelper(this);
             SQLiteDatabase db = dbHelper.getWritableDatabase()) {
            ContentValues values = new ContentValues();
            values.put(BookmarkOpenHelper.TITLE_COLUMN_NAME, title);
            values.put(BookmarkOpenHelper.URL_COLUMN_NAME, url);
            db.insert(BookmarkOpenHelper.BOOKMARKS_TABLE_NAME, null, values);
        }
    }

    private void showTextSizeDialog() {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_text_size, null);
        TextView sizeLabel = dialogView.findViewById(R.id.text_size_label);
        Slider slider = dialogView.findViewById(R.id.text_size_slider);

        int currentZoom = getSavedTextZoom();
        int snappedZoom = Math.round(currentZoom / 5f) * 5;
        slider.setValue(Math.max(75f, Math.min(200f, snappedZoom)));
        sizeLabel.setText(getString(R.string.text_size_value, (int) slider.getValue()));

        slider.addOnChangeListener((s, value, fromUser) -> {
            int zoom = Math.round(value);
            sizeLabel.setText(getString(R.string.text_size_value, zoom));
            mWebView.getSettings().setTextZoom(zoom);
            saveTextZoom(zoom);
        });

        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.text_size)
                .setView(dialogView)
                .setNeutralButton(R.string.reset, null)
                .setPositiveButton(R.string.done, null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(v -> {
            slider.setValue(DEFAULT_TEXT_ZOOM);
            sizeLabel.setText(getString(R.string.text_size_value, DEFAULT_TEXT_ZOOM));
            mWebView.getSettings().setTextZoom(DEFAULT_TEXT_ZOOM);
            saveTextZoom(DEFAULT_TEXT_ZOOM);
        }));

        dialog.show();
    }

    static String formatDisplayPath(String url) {
        if (TextUtils.isEmpty(url)) {
            return "";
        }
        if (url.startsWith(ASSET_PREFIX)) {
            return url.substring(ASSET_PREFIX.length());
        }
        return url;
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        MenuInflater inflater = getMenuInflater();
        inflater.inflate(R.menu.menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.home) {
            mWebView.loadUrl(HOME_URL);
            return true;
        } else if (id == R.id.random) {
            mWebView.loadUrl(suttas[rand.nextInt(suttas.length)]);
            return true;
        } else if (id == R.id.gotobookmarks) {
            Intent bookmarksIntent = new Intent(Start.this, Bookmarks.class);
            bookmarksLauncher.launch(bookmarksIntent);
            return true;
        } else if (id == R.id.gotonewbookmark) {
            showAddBookmarkDialog();
            return true;
        } else if (id == R.id.menu_item_share) {
            shareCurrentPage();
            return true;
        } else if (id == R.id.text_size) {
            showTextSizeDialog();
            return true;
        } else {
            return super.onOptionsItemSelected(item);
        }
    }
    
    private String[] suttas = {
    		"file:///android_asset/tipitaka/an/an01/an01.021-040.than.html",
    		"file:///android_asset/tipitaka/an/an01/an01.031-040x.wood.html",
    		"file:///android_asset/tipitaka/an/an01/an01.045-046.than.html",
    		"file:///android_asset/tipitaka/an/an01/an01.047.than.html",
    		"file:///android_asset/tipitaka/an/an01/an01.048.than.html",
    		"file:///android_asset/tipitaka/an/an01/an01.049.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.005.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.009.irel.html",
    		"file:///android_asset/tipitaka/an/an02/an02.009.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.018.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.019.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.021.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.023.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.025.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.030.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.031.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.033.niza.html",
    		"file:///android_asset/tipitaka/an/an02/an02.038.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.046.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.098.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.119.than.html",
    		"file:///android_asset/tipitaka/an/an02/an02.125-126.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.002.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.015.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.022.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.033.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.034.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.038.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.040.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.047.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.048.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.051.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.052.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.057.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.060.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.061.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.062.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.065.soma.html",
    		"file:///android_asset/tipitaka/an/an03/an03.065.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.066.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.067.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.068.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.069.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.070.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.071.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.072.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.073.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.076.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.077.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.078.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.081.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.083.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.085.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.086.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.088.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.089.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.091.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.094.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.099.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.100.01-10.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.100.11-15.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.105.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.120.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.123.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.126.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.130.than.html",
    		"file:///android_asset/tipitaka/an/an03/an03.134.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.001.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.005.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.010.niza.html",
    		"file:///android_asset/tipitaka/an/an04/an04.010.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.019.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.024.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.028.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.031.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.032.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.035.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.036.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.037.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.041.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.042.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.045.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.049.olen.html",
    		"file:///android_asset/tipitaka/an/an04/an04.049.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.050.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.055.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.062.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.067.piya.html",
    		"file:///android_asset/tipitaka/an/an04/an04.067.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.073.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.077.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.079.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.085.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.094.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.095.budd.html",
    		"file:///android_asset/tipitaka/an/an04/an04.095.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.096.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.099.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.102.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.111.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.113.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.113.wood.html",
    		"file:///android_asset/tipitaka/an/an04/an04.115.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.123.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.124.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.125.nymo.html",
    		"file:///android_asset/tipitaka/an/an04/an04.125.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.126.nymo.html",
    		"file:///android_asset/tipitaka/an/an04/an04.126.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.144.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.159.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.170.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.174.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.178.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.179.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.181.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.183.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.184.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.192.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.199.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.200.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.235.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.252.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.255.than.html",
    		"file:///android_asset/tipitaka/an/an04/an04.259.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.002.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.020.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.025.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.027.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.028.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.029.agku.html",
    		"file:///android_asset/tipitaka/an/an05/an05.029.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.030.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.034.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.036.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.037.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.038.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.041.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.043.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.049.hekh.html",
    		"file:///android_asset/tipitaka/an/an05/an05.049.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.051.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.053.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.057.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.064.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.073.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.075.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.076.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.077.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.078.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.079.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.080.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.095.niza.html",
    		"file:///android_asset/tipitaka/an/an05/an05.096.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.097.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.098.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.114.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.121.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.129.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.130.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.139.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.140.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.148.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.159.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.161.nymo.html",
    		"file:///android_asset/tipitaka/an/an05/an05.161.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.162.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.165.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.175.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.176.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.177.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.179.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.180.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.196.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.198.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.199.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.200.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.202.than.html",
    		"file:///android_asset/tipitaka/an/an05/an05.254.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.012.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.013.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.016.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.019.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.020.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.037.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.038.niza.html",
    		"file:///android_asset/tipitaka/an/an06/an06.041.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.042.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.045.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.046.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.047.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.049.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.051.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.054.olen.html",
    		"file:///android_asset/tipitaka/an/an06/an06.055.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.063.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.085.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.086.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.087.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.088.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.097.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.102.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.103.than.html",
    		"file:///android_asset/tipitaka/an/an06/an06.104.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.006.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.007.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.011.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.012.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.015.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.021.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.035.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.046.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.048.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.049.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.051.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.056.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.058.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.060.nymo.html",
    		"file:///android_asset/tipitaka/an/an07/an07.060.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.063.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.064.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.068.yaho.html",
    		"file:///android_asset/tipitaka/an/an07/an07.070.than.html",
    		"file:///android_asset/tipitaka/an/an07/an07.079.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.002.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.006.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.007.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.008.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.009.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.013.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.014.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.023.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.024.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.025.kuma.html",
    		"file:///android_asset/tipitaka/an/an08/an08.026.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.028.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.030.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.039.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.040.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.041.vaka.html",
    		"file:///android_asset/tipitaka/an/an08/an08.043.khan.html",
    		"file:///android_asset/tipitaka/an/an08/an08.053.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.054.nara.html",
    		"file:///android_asset/tipitaka/an/an08/an08.054.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.059.kuma.html",
    		"file:///android_asset/tipitaka/an/an08/an08.063.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.080.than.html",
    		"file:///android_asset/tipitaka/an/an08/an08.086.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.001.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.007.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.013.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.014.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.015.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.016.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.020.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.031.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.032.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.033.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.034.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.035.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.036.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.037.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.038.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.039.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.040.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.041.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.042.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.043.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.044.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.045.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.062.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.063.than.html",
    		"file:///android_asset/tipitaka/an/an09/an09.064.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.006.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.007.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.013.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.015.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.017.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.020.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.024.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.027x.nypo.html",
    		"file:///android_asset/tipitaka/an/an10/an10.029.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.046.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.048.piya.html",
    		"file:///android_asset/tipitaka/an/an10/an10.048.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.051.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.054.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.058.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.060.piya.html",
    		"file:///android_asset/tipitaka/an/an10/an10.060.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.065.niza.html",
    		"file:///android_asset/tipitaka/an/an10/an10.066.niza.html",
    		"file:///android_asset/tipitaka/an/an10/an10.069.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.070.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.071.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.080.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.081.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.092.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.093.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.094.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.095.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.096.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.103.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.104.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.108.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.118.niza.html",
    		"file:///android_asset/tipitaka/an/an10/an10.176.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.177.than.html",
    		"file:///android_asset/tipitaka/an/an10/an10.208.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.001.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.002.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.010.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.012.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.013.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.016.piya.html",
    		"file:///android_asset/tipitaka/an/an11/an11.016.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.017.than.html",
    		"file:///android_asset/tipitaka/an/an11/an11.018.than.html",
    		"file:///android_asset/tipitaka/dn/dn.01.0.bodh.html",
    		"file:///android_asset/tipitaka/dn/dn.02.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.09.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.11.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.12.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.15.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.16.1-6.vaji.html",
    		"file:///android_asset/tipitaka/dn/dn.16.5-6.than.html",
    		"file:///android_asset/tipitaka/dn/dn.20.0.piya.html",
    		"file:///android_asset/tipitaka/dn/dn.20.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.21.2x.than.html",
    		"file:///android_asset/tipitaka/dn/dn.22.0.bpit.html",
    		"file:///android_asset/tipitaka/dn/dn.22.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.26.0.than.html",
    		"file:///android_asset/tipitaka/dn/dn.31.0.ksw0.html",
    		"file:///android_asset/tipitaka/dn/dn.31.0.nara.html",
    		"file:///android_asset/tipitaka/dn/dn.32.0.piya.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp-buddh-than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.01.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.01.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.02.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.02.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.03.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.03.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.04.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.04.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.05.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.05.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.06.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.06.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.07.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.07.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.08.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.08.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.09.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.09.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.10.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.10.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.11.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.11.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.12.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.12.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.13.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.13.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.13x.olen.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.14.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.14.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.15.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.15.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.16.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.16.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.17.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.17.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.18.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.18.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.19.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.19.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.20.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.20.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.21.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.21.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.22.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.22.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.23.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.23.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.24.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.24.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.25.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.25.than.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.26.budd.html",
    		"file:///android_asset/tipitaka/kn/dhp/dhp.26.than.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.1.001-027.than.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.1.024-027.irel.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.2.028-049.than.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.2.042-049x.irel.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.3.050-099.than.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.3.072-090x.irel.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.4.100-112.than.html",
    		"file:///android_asset/tipitaka/kn/iti/iti.4.106-112x.irel.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.1-9.than.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.1-9x.piya.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.5.nara.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.5.soni.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.9.amar.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.9.budd.html",
    		"file:///android_asset/tipitaka/kn/khp/khp.9.nymo.html",
    		"file:///android_asset/tipitaka/kn/miln/miln.2x.kell.html",
    		"file:///android_asset/tipitaka/kn/miln/miln.3x.kell.html",
    		"file:///android_asset/tipitaka/kn/miln/miln.5x.horn.html",
    		"file:///android_asset/tipitaka/kn/miln/miln.5x.olen.html",
    		"file:///android_asset/tipitaka/kn/miln/miln.intro.kell.html",
    		"file:///android_asset/tipitaka/kn/nm/nm.2.04.olen.html",
    		"file:///android_asset/tipitaka/kn/pv/pv.1.05.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.01.nypo.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.01.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.02.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.03.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.04.olen.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.04.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.04.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.05.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.06.nara.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.06.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.07.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.08.amar.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.08.budd.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.08.nymo.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.08.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.08.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.10.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.10.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.11.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.1.12.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.01.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.01.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.03.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.03.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.04.nara.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.04.piya.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.04.soni.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.04.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.06.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.08.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.08.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.09.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.09.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.10.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.10.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.11.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.2.14.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.01.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.02.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.02.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.03.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.08.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.08.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.11.olen.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.11.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.12.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.12.olen.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.3.12.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.01.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.02.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.03.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.04.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.04.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.05.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.05.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.06.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.06.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.07.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.08.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.09.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.10.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.11.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.11.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.12.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.13.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.14.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.15.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.15.olen.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.15.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.4.16.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.01.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.01.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.02.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.03.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.03.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.04.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.04.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.05.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.06.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.07.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.08.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.09.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.10.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.11.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.12.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.13.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.14.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.15.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.15.than.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.16.irel.html",
    		"file:///android_asset/tipitaka/kn/snp/snp.5.16.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.01.00x.hekh.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.01.00x.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.13.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.13x.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.16.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.24.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.26.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.27.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.30.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.37.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.02.46.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.03.05.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.03.08.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.03.13.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.03.14.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.03.15.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.04.08.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.04.10.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.05.01.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.05.08.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.05.09.norm.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.05.10.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.02.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.06.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.09.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.10.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.12.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.13.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.06.13.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.07.01.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.08.01.bodh.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.09.00x.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.10.01.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.10.02.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.10.02.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.10.05.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.11.01.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.12.02.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.14.01.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.14.02.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.15.01.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.15.02.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.16.01.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.16.04.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.16.07.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.16.08.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.16.08.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.17.02.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.17.03.hekh.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.17.03.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.18.00.than.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.18.00x.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.19.00.khan.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.19.00x.olen.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.21.00.irel.html",
    		"file:///android_asset/tipitaka/kn/thag/thag.21.00x.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.01.00x.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.02.03.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.03.02.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.03.04.rhyc.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.03.04.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.03.05.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.04.01.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.02.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.04.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.04.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.06.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.08.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.08.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.09.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.10.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.10.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.11.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.11.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.05.12.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.01.olen.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.01.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.02.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.04.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.05.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.06.olen.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.06.07.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.10.01.hekh.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.10.01.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.12.01.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.13.01.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.13.02.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.13.05.than.html",
    		"file:///android_asset/tipitaka/kn/thig/thig.14.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.01.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.02.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.03.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.06.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.10.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.1.10.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.01.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.05.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.06.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.07.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.09.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.10.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.2.10.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.01.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.02.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.05.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.07.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.08.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.3.10.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.01.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.05.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.06.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.07.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.09.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.4.10.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.05.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.05.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.06.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.07.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.09.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.5.10.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.04.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.05.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.06.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.07.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.08.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.09.olen.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.6.09.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.05.niza.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.06.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.09.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.09.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.7.10.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.01.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.01.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.02.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.02.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.03.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.03.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.04.irel.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.04.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.08.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.09.than.html",
    		"file:///android_asset/tipitaka/kn/ud/ud.8.10.than.html",
    		"file:///android_asset/tipitaka/kn/vv/vv.1.16.irel.html",
    		"file:///android_asset/tipitaka/kn/vv/vv.3.07.irel.html",
    		"file:///android_asset/tipitaka/mn/mn.001.than.html",
    		"file:///android_asset/tipitaka/mn/mn.002.bpit.html",
    		"file:///android_asset/tipitaka/mn/mn.002.than.html",
    		"file:///android_asset/tipitaka/mn/mn.004.than.html",
    		"file:///android_asset/tipitaka/mn/mn.007.nypo.html",
    		"file:///android_asset/tipitaka/mn/mn.008.nypo.html",
    		"file:///android_asset/tipitaka/mn/mn.009.ntbb.html",
    		"file:///android_asset/tipitaka/mn/mn.009.than.html",
    		"file:///android_asset/tipitaka/mn/mn.010.nysa.html",
    		"file:///android_asset/tipitaka/mn/mn.010.soma.html",
    		"file:///android_asset/tipitaka/mn/mn.010.than.html",
    		"file:///android_asset/tipitaka/mn/mn.011.ntbb.html",
    		"file:///android_asset/tipitaka/mn/mn.012.ntbb.html",
    		"file:///android_asset/tipitaka/mn/mn.013.than.html",
    		"file:///android_asset/tipitaka/mn/mn.014.than.html",
    		"file:///android_asset/tipitaka/mn/mn.018.than.html",
    		"file:///android_asset/tipitaka/mn/mn.019.than.html",
    		"file:///android_asset/tipitaka/mn/mn.020.soma.html",
    		"file:///android_asset/tipitaka/mn/mn.020.than.html",
    		"file:///android_asset/tipitaka/mn/mn.021x.budd.html",
    		"file:///android_asset/tipitaka/mn/mn.021x.than.html",
    		"file:///android_asset/tipitaka/mn/mn.022.nypo.html",
    		"file:///android_asset/tipitaka/mn/mn.022.than.html",
    		"file:///android_asset/tipitaka/mn/mn.024.than.html",
    		"file:///android_asset/tipitaka/mn/mn.026.than.html",
    		"file:///android_asset/tipitaka/mn/mn.027.than.html",
    		"file:///android_asset/tipitaka/mn/mn.028.than.html",
    		"file:///android_asset/tipitaka/mn/mn.029.than.html",
    		"file:///android_asset/tipitaka/mn/mn.030.than.html",
    		"file:///android_asset/tipitaka/mn/mn.033.than.html",
    		"file:///android_asset/tipitaka/mn/mn.034x.olen.html",
    		"file:///android_asset/tipitaka/mn/mn.035.than.html",
    		"file:///android_asset/tipitaka/mn/mn.036.than.html",
    		"file:///android_asset/tipitaka/mn/mn.038.than.html",
    		"file:///android_asset/tipitaka/mn/mn.039.than.html",
    		"file:///android_asset/tipitaka/mn/mn.041.nymo.html",
    		"file:///android_asset/tipitaka/mn/mn.041.than.html",
    		"file:///android_asset/tipitaka/mn/mn.043.than.html",
    		"file:///android_asset/tipitaka/mn/mn.044.than.html",
    		"file:///android_asset/tipitaka/mn/mn.045.than.html",
    		"file:///android_asset/tipitaka/mn/mn.049.than.html",
    		"file:///android_asset/tipitaka/mn/mn.052.than.html",
    		"file:///android_asset/tipitaka/mn/mn.053.than.html",
    		"file:///android_asset/tipitaka/mn/mn.054x.than.html",
    		"file:///android_asset/tipitaka/mn/mn.057.nymo.html",
    		"file:///android_asset/tipitaka/mn/mn.058.than.html",
    		"file:///android_asset/tipitaka/mn/mn.059.nypo.html",
    		"file:///android_asset/tipitaka/mn/mn.059.than.html",
    		"file:///android_asset/tipitaka/mn/mn.060.than.html",
    		"file:///android_asset/tipitaka/mn/mn.061.than.html",
    		"file:///android_asset/tipitaka/mn/mn.062.than.html",
    		"file:///android_asset/tipitaka/mn/mn.063.than.html",
    		"file:///android_asset/tipitaka/mn/mn.066.than.html",
    		"file:///android_asset/tipitaka/mn/mn.070.than.html",
    		"file:///android_asset/tipitaka/mn/mn.072.than.html",
    		"file:///android_asset/tipitaka/mn/mn.074.than.html",
    		"file:///android_asset/tipitaka/mn/mn.075x.than.html",
    		"file:///android_asset/tipitaka/mn/mn.078.than.html",
    		"file:///android_asset/tipitaka/mn/mn.082.than.html",
    		"file:///android_asset/tipitaka/mn/mn.086.than.html",
    		"file:///android_asset/tipitaka/mn/mn.087.than.html",
    		"file:///android_asset/tipitaka/mn/mn.090.than.html",
    		"file:///android_asset/tipitaka/mn/mn.093.than.html",
    		"file:///android_asset/tipitaka/mn/mn.095x.nymo.html",
    		"file:///android_asset/tipitaka/mn/mn.095x.than.html",
    		"file:///android_asset/tipitaka/mn/mn.097.than.html",
    		"file:///android_asset/tipitaka/mn/mn.101.than.html",
    		"file:///android_asset/tipitaka/mn/mn.105.than.html",
    		"file:///android_asset/tipitaka/mn/mn.106.than.html",
    		"file:///android_asset/tipitaka/mn/mn.107.horn.html",
    		"file:///android_asset/tipitaka/mn/mn.108.than.html",
    		"file:///android_asset/tipitaka/mn/mn.109.than.html",
    		"file:///android_asset/tipitaka/mn/mn.110.than.html",
    		"file:///android_asset/tipitaka/mn/mn.111.than.html",
    		"file:///android_asset/tipitaka/mn/mn.113.than.html",
    		"file:///android_asset/tipitaka/mn/mn.116.piya.html",
    		"file:///android_asset/tipitaka/mn/mn.117.than.html",
    		"file:///android_asset/tipitaka/mn/mn.118.than.html",
    		"file:///android_asset/tipitaka/mn/mn.119.than.html",
    		"file:///android_asset/tipitaka/mn/mn.121.than.html",
    		"file:///android_asset/tipitaka/mn/mn.122.than.html",
    		"file:///android_asset/tipitaka/mn/mn.125.horn.html",
    		"file:///android_asset/tipitaka/mn/mn.126.than.html",
    		"file:///android_asset/tipitaka/mn/mn.130.than.html",
    		"file:///android_asset/tipitaka/mn/mn.131.nana.html",
    		"file:///android_asset/tipitaka/mn/mn.131.than.html",
    		"file:///android_asset/tipitaka/mn/mn.135.nymo.html",
    		"file:///android_asset/tipitaka/mn/mn.135.than.html",
    		"file:///android_asset/tipitaka/mn/mn.136.nymo.html",
    		"file:///android_asset/tipitaka/mn/mn.136.than.html",
    		"file:///android_asset/tipitaka/mn/mn.137.than.html",
    		"file:///android_asset/tipitaka/mn/mn.138.than.html",
    		"file:///android_asset/tipitaka/mn/mn.140.than.html",
    		"file:///android_asset/tipitaka/mn/mn.141.piya.html",
    		"file:///android_asset/tipitaka/mn/mn.141.than.html",
    		"file:///android_asset/tipitaka/mn/mn.143.than.html",
    		"file:///android_asset/tipitaka/mn/mn.143x.olen.html",
    		"file:///android_asset/tipitaka/mn/mn.146.than.html",
    		"file:///android_asset/tipitaka/mn/mn.147.than.html",
    		"file:///android_asset/tipitaka/mn/mn.148.than.html",
    		"file:///android_asset/tipitaka/mn/mn.149.than.html",
    		"file:///android_asset/tipitaka/mn/mn.152.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.003.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.009.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.010.irel.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.010.olen.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.017.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.018.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.020.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.025.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.038.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.041.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.042.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.069.than.html",
    		"file:///android_asset/tipitaka/sn/sn01/sn01.071.than.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.006.olen.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.008.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.009.piya.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.010.piya.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.019.than.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.025.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn02/sn02.026.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.008.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.013.olen.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.013.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.014.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.015.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.017.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.019.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.023.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.024.than.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.025.olen.html",
    		"file:///android_asset/tipitaka/sn/sn03/sn03.025.than.html",
    		"file:///android_asset/tipitaka/sn/sn04/sn04.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn04/sn04.013.than.html",
    		"file:///android_asset/tipitaka/sn/sn04/sn04.019.than.html",
    		"file:///android_asset/tipitaka/sn/sn04/sn04.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.001.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.002.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.002.olen.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.003.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.004.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.005.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.006.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.007.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.008.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.009.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.010.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn05/sn05.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn06/sn06.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn06/sn06.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn06/sn06.013.olen.html",
    		"file:///android_asset/tipitaka/sn/sn06/sn06.015.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.001.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.002.budd.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.002.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.011.piya.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.012.olen.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.014.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.017.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.018.olen.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.018.than.html",
    		"file:///android_asset/tipitaka/sn/sn07/sn07.021.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn08/sn08.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn09/sn09.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn09/sn09.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn09/sn09.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn09/sn09.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn09/sn09.014.olen.html",
    		"file:///android_asset/tipitaka/sn/sn09/sn09.014.than.html",
    		"file:///android_asset/tipitaka/sn/sn10/sn10.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn10/sn10.012.piya.html",
    		"file:///android_asset/tipitaka/sn/sn10/sn10.012.than.html",
    		"file:///android_asset/tipitaka/sn/sn11/sn11.003.piya.html",
    		"file:///android_asset/tipitaka/sn/sn11/sn11.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn11/sn11.004.olen.html",
    		"file:///android_asset/tipitaka/sn/sn11/sn11.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.010.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.011.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.012.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.012.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.015.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.015.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.016.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.017.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.017x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.019.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.022x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.023.bodh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.023.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.023x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.025.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.031.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.031x.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.035.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.038.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.038.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.044.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.046.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.048.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.052.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.060x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.061.niza.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.061.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.063.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.063.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.064.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.064.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.065.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.067.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.068.than.html",
    		"file:///android_asset/tipitaka/sn/sn12/sn12.070.than.html",
    		"file:///android_asset/tipitaka/sn/sn13/sn13.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn13/sn13.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn13/sn13.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn14/sn14.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn15/sn15.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn15/sn15.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn15/sn15.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn15/sn15.012.than.html",
    		"file:///android_asset/tipitaka/sn/sn15/sn15.013.than.html",
    		"file:///android_asset/tipitaka/sn/sn15/sn15.014.than.html",
    		"file:///android_asset/tipitaka/sn/sn16/sn16.001.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn16/sn16.002.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn16/sn16.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn16/sn16.013.than.html",
    		"file:///android_asset/tipitaka/sn/sn16/sn16.013.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn17/sn17.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn17/sn17.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn17/sn17.005.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn17/sn17.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn20/sn20.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn20/sn20.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn20/sn20.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn20/sn20.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn20/sn20.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn21/sn21.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn21/sn21.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn21/sn21.006.niza.html",
    		"file:///android_asset/tipitaka/sn/sn21/sn21.008.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn21/sn21.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.007.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.022.niza.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.022.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.022.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.023.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.036.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.039.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.040.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.041.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.042.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.043.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.047.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.047.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.048.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.049.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.053.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.054.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.055.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.056.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.057.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.058.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.059.mend.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.059.nymo.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.059.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.060.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.063.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.079.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.080.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.080.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.081.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.083.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.084.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.084x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.085.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.086.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.086.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.087x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.089.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.089x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.090.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.093.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.095.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.097.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.099.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.100.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.101.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.109.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.110.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.121.than.html",
    		"file:///android_asset/tipitaka/sn/sn22/sn22.122.than.html",
    		"file:///android_asset/tipitaka/sn/sn23/sn23.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn25/sn25.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn27/sn27.001-010.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.023.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.024.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.028.nymo.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.028.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.063.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.063.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.069.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.074.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.075.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.080.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.082.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.085.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.088.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.093.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.095.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.095.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.097.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.099.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.101.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.115.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.120.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.127.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.127.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.132.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.133.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.135.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.145.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.145.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.152.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.153.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.187.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.189.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.191.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.191.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.193.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.197.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.199.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.200.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.202.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.203x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.204.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.204.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.205.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.205x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.206.than.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.206x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn35/sn35.207.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.001.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.002.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.003.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.004.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.005.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.006.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.007.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.008.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.009.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.010.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.011.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.012.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.014.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.015.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.019.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.019.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.021.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.021.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.022.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.022.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.023.than.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.031.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn36/sn36.031.than.html",
    		"file:///android_asset/tipitaka/sn/sn37/sn37.034.than.html",
    		"file:///android_asset/tipitaka/sn/sn38/sn38.014.than.html",
    		"file:///android_asset/tipitaka/sn/sn40/sn40.009.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.005.niza.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn41/sn41.010.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.007.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn42/sn42.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.003.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.004.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.005.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn44/sn44.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn45/sn45.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn45/sn45.002.than.html",
    		"file:///android_asset/tipitaka/sn/sn45/sn45.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn45/sn45.159.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn45/sn45.165.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn45/sn45.171.than.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.014.piya.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.014.than.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.016.piya.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.051.than.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.053.than.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.053.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.054x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn46/sn46.055.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.007.olen.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.007.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.010.olen.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.010.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.010x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.013.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.013.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.014.nypo.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.019.olen.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.019.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.035.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.037.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.038.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.040.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.041.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.042.than.html",
    		"file:///android_asset/tipitaka/sn/sn47/sn47.046.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.038.than.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.039.than.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.041.than.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.042.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.044.than.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.053.than.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.054.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn48/sn48.056.than.html",
    		"file:///android_asset/tipitaka/sn/sn51/sn51.015.than.html",
    		"file:///android_asset/tipitaka/sn/sn51/sn51.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn52/sn52.010.than.html",
    		"file:///android_asset/tipitaka/sn/sn54/sn54.006.than.html",
    		"file:///android_asset/tipitaka/sn/sn54/sn54.008.than.html",
    		"file:///android_asset/tipitaka/sn/sn54/sn54.009.than.html",
    		"file:///android_asset/tipitaka/sn/sn54/sn54.013.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.001.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.021.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.022.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.024.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.030.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.031.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.032.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.033.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.040.than.html",
    		"file:///android_asset/tipitaka/sn/sn55/sn55.054.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.009.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.011.harv.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.011.nymo.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.011.piya.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.011.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.020.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.022x.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.031.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.031.wlsh.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.035.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.036.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.042.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.044.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.045.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.046.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.048.than.html",
    		"file:///android_asset/tipitaka/sn/sn56/sn56.102-113.than.html",
    		"file:///android_asset/tipitaka/vin/cv/cv.05.06.01x.olen.html",
    		"file:///android_asset/tipitaka/vin/cv/cv.08x.than.html",
    		"file:///android_asset/tipitaka/vin/mv/mv.01.23.01-10.than.html",
    		"file:///android_asset/tipitaka/vin/mv/mv.06.40.01.than.html",
    		"file:///android_asset/tipitaka/vin/mv/mv.08.26.01-08.than.html",
    		"file:///android_asset/tipitaka/vin/mv/mv.10.02.03-20.than.html"
    	};
    
}