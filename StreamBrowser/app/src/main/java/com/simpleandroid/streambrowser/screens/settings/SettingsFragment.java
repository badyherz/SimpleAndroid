package com.simpleandroid.streambrowser.screens.settings;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.format.DateUtils;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.WebStorage;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.NumberFormat;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.blocklist.BlocklistInfo;
import com.simpleandroid.streambrowser.blocklist.BlocklistManager;
import com.simpleandroid.streambrowser.screens.browser.BrowserViewModel;
import com.simpleandroid.streambrowser.screens.main.MainViewModel;
import com.simpleandroid.streambrowser.screens.main.SnackbarRequest;
import com.simpleandroid.streambrowser.screens.sheet.SheetFragment;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.Dialogs;
import com.simpleandroid.streambrowser.utils.UrlUtils;
import com.simpleandroid.streambrowser.utils.async.Async;

/** How the app behaves. How it looks is in the customization page. */
public class SettingsFragment extends SheetFragment {

    static final String REPOSITORY_URL = "https://github.com/badyherz/SimpleAndroid";

    static final String UPSTREAM_URL = "https://github.com/nhcodes/StreamBrowser";

    public SettingsFragment() {
        super(R.layout.fragment_settings_page, R.string.navigation_title_settings);
    }

    private SettingsManager settings;

    private BrowserViewModel browserViewModel;

    private MainViewModel mainViewModel;

    private SettingsUi ui;

    private BlocklistManager blocklists;

    /** Shown while a block list is downloaded. */
    private AlertDialog progressDialog;

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        settings = new SettingsManager(requireContext());
        browserViewModel = new ViewModelProvider(requireActivity()).get(BrowserViewModel.class);
        mainViewModel = new ViewModelProvider(requireActivity()).get(MainViewModel.class);
        blocklists = BlocklistManager.getInstance(requireContext());

        LinearLayout content = view.findViewById(R.id.settings_content);
        ui = new SettingsUi(requireContext(), content);

        render();
    }

    private void render() {
        ui.clear();

        //browser
        ui.section(R.string.settings_section_browser);
        ui.switchRow(R.string.settings_desktop_mode, settings.isDesktopMode(), true, checked -> browserViewModel.setDesktopMode(checked));

        SearchEngine[] engines = SearchEngine.values();
        ui.actionRow(R.string.settings_search_engine, settings.getSearchEngine().getTitle(), () -> {
            String[] labels = new String[engines.length];
            int selected = 0;
            for (int i = 0; i < engines.length; i++) {
                labels[i] = engines[i].getTitle();
                if (engines[i] == settings.getSearchEngine()) selected = i;
            }
            ui.chooseOne(R.string.settings_search_engine, labels, selected, which -> {
                settings.setSearchEngine(engines[which]);
                render();
            });
        });

        ui.switchRow(R.string.settings_block_ads, settings.isBlockAds(), true, checked -> settings.setBlockAds(checked));
        ui.note(R.string.settings_block_ads_note);

        ui.switchRow(R.string.settings_block_redirects, settings.isBlockRedirects(), true, checked -> {
            settings.setBlockRedirects(checked);
            render(); //the next switch depends on this one
        });
        ui.switchRow(R.string.settings_show_redirect_messages, settings.isShowRedirectMessages(), settings.isBlockRedirects(),
                checked -> settings.setShowRedirectMessages(checked));
        ui.note(R.string.settings_redirects_note);

        //block lists
        ui.section(R.string.settings_section_blocklists);
        for (BlocklistInfo info : blocklists.getLists()) {
            ui.actionRow(info.getName(), blocklistSummary(info), () -> showBlocklistOptions(info));
        }
        ui.actionRow(R.string.settings_blocklist_add, null, this::askForBlocklistAddress);
        ui.note(R.string.settings_blocklists_note);

        //playback
        ui.section(R.string.settings_section_playback);
        ui.switchRow(R.string.settings_resume_playback, settings.isResumePlayback(), true, checked -> settings.setResumePlayback(checked));
        ui.note(R.string.settings_resume_note);

        //cast
        ui.section(R.string.settings_section_cast);
        ui.switchRow(R.string.settings_use_proxy, settings.isUseProxy(), true, checked -> settings.setUseProxy(checked));
        ui.note(R.string.settings_proxy_note);

        //data
        ui.section(R.string.settings_section_data);
        ui.actionRow(R.string.settings_clear_site_data, getString(R.string.settings_clear_site_data_summary), () ->
                Dialogs.confirm(requireContext(), R.string.dialog_site_data_title, getString(R.string.dialog_site_data_message),
                        R.string.dialog_clear, this::clearSiteData));

        //about
        ui.section(R.string.settings_section_about);
        ui.textBlock(getString(R.string.app_name), versionText());
        ui.linkBlock(getString(R.string.settings_part_of), null, REPOSITORY_URL, () -> openLink(REPOSITORY_URL));

        //credit: this app builds on the work of nhcodes (keep this at the very bottom)
        ui.linkBlock(getString(R.string.settings_based_on), null, UPSTREAM_URL, () -> openLink(UPSTREAM_URL));
    }

    @Override
    public void onDestroyView() {
        dismissProgress();
        super.onDestroyView();
    }

    //block lists

    private String blocklistSummary(BlocklistInfo info) {
        String host = UrlUtils.getHostFromURL(info.getUrl());
        String domains = NumberFormat.getIntegerInstance().format(info.getDomainCount());
        CharSequence updated = DateUtils.getRelativeTimeSpanString(info.getUpdated(), System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS);
        return getString(R.string.blocklist_summary, host, domains, updated);
    }

    private void askForBlocklistAddress() {
        Dialogs.promptUrl(requireContext(), R.string.dialog_blocklist_add_title, R.string.dialog_blocklist_add_hint,
                null, R.string.dialog_add, address -> importBlocklist(address, R.string.blocklist_added));
    }

    private void showBlocklistOptions(BlocklistInfo info) {
        String[] items = {getString(R.string.blocklist_update), getString(R.string.blocklist_remove)};
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(info.getName())
                .setItems(items, (dialog, which) -> {
                    if (which == 0) {
                        importBlocklist(info.getUrl(), R.string.blocklist_updated);
                    } else {
                        Dialogs.confirm(requireContext(), R.string.dialog_blocklist_remove_title,
                                getString(R.string.dialog_blocklist_remove_message, info.getName()),
                                R.string.blocklist_remove, () -> removeBlocklist(info));
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    /** What the background thread found out: the list, or why there is none. */
    private static class ImportResult {
        BlocklistInfo info;
        BlocklistManager.BlocklistException error;
    }

    /** Downloads the list in the background (with a waiting dialog) and tells the user how it went. */
    private void importBlocklist(String address, @StringRes int successMessage) {
        Context appContext = requireContext().getApplicationContext();
        MainViewModel main = mainViewModel;

        dismissProgress();
        progressDialog = new MaterialAlertDialogBuilder(requireContext())
                .setMessage(R.string.blocklist_working)
                .setCancelable(false)
                .show();

        Async.execute(() -> {
            ImportResult result = new ImportResult();
            try {
                result.info = blocklists.importList(address);
            } catch (BlocklistManager.BlocklistException e) {
                result.error = e;
            } catch (Throwable t) { //also an OutOfMemoryError: the dialog must never stay open
                AppUtils.log("importing a block list failed", t);
                result.error = new BlocklistManager.BlocklistException(BlocklistManager.Error.STORAGE, t.getMessage());
            }
            return result;
        }, result -> {
            dismissProgress();
            String message = result.info != null
                    ? appContext.getString(successMessage, result.info.getName(), NumberFormat.getIntegerInstance().format(result.info.getDomainCount()))
                    : errorMessage(appContext, result.error);
            main.showSnackbar(new SnackbarRequest(message));
            renderIfShown();
        });
    }

    private void removeBlocklist(BlocklistInfo info) {
        Context appContext = requireContext().getApplicationContext();
        MainViewModel main = mainViewModel;

        Async.execute(() -> {
            try {
                blocklists.removeList(info.getId());
                return null;
            } catch (BlocklistManager.BlocklistException e) {
                return e;
            } catch (Throwable t) {
                AppUtils.log("removing a block list failed", t);
                return new BlocklistManager.BlocklistException(BlocklistManager.Error.STORAGE, t.getMessage());
            }
        }, error -> {
            main.showSnackbar(new SnackbarRequest(error == null
                    ? appContext.getString(R.string.blocklist_removed, info.getName())
                    : errorMessage(appContext, error)));
            renderIfShown();
        });
    }

    private static String errorMessage(Context context, BlocklistManager.BlocklistException error) {
        switch (error.getError()) {
            case INVALID_ADDRESS:
                return context.getString(R.string.blocklist_error_address);
            case TOO_MANY_LISTS:
                return context.getString(R.string.blocklist_error_too_many, BlocklistManager.MAX_LISTS);
            case TOO_LARGE:
                return context.getString(R.string.blocklist_error_too_large);
            case NOT_A_LIST:
                return context.getString(R.string.blocklist_error_not_a_list);
            case DOWNLOAD_FAILED:
                return context.getString(R.string.blocklist_error_download, error.getDetail() != null ? error.getDetail() : "?");
            default:
                return context.getString(R.string.blocklist_error_storage);
        }
    }

    private void dismissProgress() {
        if (progressDialog != null) {
            try {
                progressDialog.dismiss();
            } catch (RuntimeException e) {
                AppUtils.log("dismissProgress()", e); //the window is already gone
            }
            progressDialog = null;
        }
    }

    /** Shows the changed lists, unless the settings page was closed in the meantime. */
    private void renderIfShown() {
        if (isAdded() && getView() != null) render();
    }

    private String versionText() {
        try {
            String version = requireContext().getPackageManager()
                    .getPackageInfo(requireContext().getPackageName(), PackageManager.PackageInfoFlags.of(0)).versionName;
            return version != null && !version.isEmpty() ? getString(R.string.settings_version, version) : null;
        } catch (Exception e) {
            return null;
        }
    }

    private void clearSiteData() {
        CookieManager cookies = CookieManager.getInstance();
        cookies.removeAllCookies(null);
        cookies.flush();
        WebStorage.getInstance().deleteAllData();
        mainViewModel.showSnackbar(new SnackbarRequest(getString(R.string.settings_site_data_cleared)));
    }

    private void openLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception e) {
            AppUtils.log("openLink()", e); //no browser installed
        }
    }

}
