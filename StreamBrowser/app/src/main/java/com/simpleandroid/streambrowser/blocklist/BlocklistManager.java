package com.simpleandroid.streambrowser.blocklist;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.HttpURLConnection;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.simpleandroid.streambrowser.utils.AdBlocker;
import com.simpleandroid.streambrowser.utils.AppUtils;
import com.simpleandroid.streambrowser.utils.UrlUtils;

/**
 * The block lists the user added. A list is downloaded once, reduced to its host names and kept in the private
 * storage of the app, one plain text file per list (one host name per line) and an index file with the addresses.
 * That is the format used from then on: the list works without internet access and is not downloaded again
 * unless the user updates it.
 * <p>
 * The host names of all lists are merged into one {@link DomainSet} that {@link AdBlocker} uses for every request
 * of a web page. Until {@link #load()} has finished (a moment after the app started) only the built-in list works.
 * <p>
 * {@link #load()}, {@link #importList(String)} and {@link #removeList(String)} block (disk and network):
 * call them on a background thread. {@link #getLists()} is quick and can be called on the main thread at any
 * time, also while a list is downloading.
 */
public class BlocklistManager {

    public static final int MAX_LISTS = 20;

    /** Limits that keep a wrong address (or a very large list) from filling the memory or the storage. */
    private static final int MAX_DOMAINS_PER_LIST = 2_000_000;
    private static final int MAX_DOMAINS_TOTAL = 3_000_000;
    private static final long MAX_DOWNLOAD_BYTES = 64L * 1024 * 1024;
    private static final long MAX_DOWNLOAD_MS = 180_000L;
    private static final int MAX_REDIRECTS = 5;

    private static final String DIRECTORY = "blocklists";
    private static final String INDEX_FILE = "index.json";

    public enum Error {
        INVALID_ADDRESS, TOO_MANY_LISTS, DOWNLOAD_FAILED, TOO_LARGE, NOT_A_LIST, STORAGE
    }

    /** Why a list could not be added, updated or removed. */
    public static class BlocklistException extends Exception {

        private final Error error;

        public BlocklistException(Error error, String detail) {
            super(detail);
            this.error = error;
        }

        public Error getError() {
            return error;
        }

        /** A short technical reason (for example "HTTP 404"), or null. */
        public String getDetail() {
            return getMessage();
        }
    }

    private static BlocklistManager instance;

    public static synchronized BlocklistManager getInstance(Context context) {
        if (instance == null) instance = new BlocklistManager(context.getApplicationContext());
        return instance;
    }

    private final File directory;

    /** Only one list is imported, updated or removed at a time (and the start-up load is not mixed with them). */
    private final Object importLock = new Object();

    /** Guards {@link #lists} and {@link #sets}; only held for a moment. */
    private final Object stateLock = new Object();

    private final List<BlocklistInfo> lists = new ArrayList<>();

    private final Map<String, DomainSet> sets = new HashMap<>();

    private BlocklistManager(Context context) {
        directory = new File(context.getFilesDir(), DIRECTORY);
    }

    /** The lists in the order they were added. */
    public List<BlocklistInfo> getLists() {
        synchronized (stateLock) {
            return new ArrayList<>(lists);
        }
    }

    //load

    /** Reads the index and the lists from the storage and hands them to the ad blocker. Call once at app start. */
    public void load() {
        synchronized (importLock) {
            List<BlocklistInfo> loadedLists = new ArrayList<>();
            Map<String, DomainSet> loadedSets = new HashMap<>();

            for (BlocklistInfo info : readIndex()) {
                File file = fileFor(info.getId());
                if (!file.isFile()) {
                    AppUtils.log("block list file is missing: " + info.getUrl());
                    continue;
                }
                DomainSet set;
                try {
                    set = readSet(file);
                } catch (IOException | RuntimeException e) {
                    AppUtils.log("could not read the block list " + info.getUrl(), e);
                    set = DomainSet.EMPTY;
                }
                loadedSets.put(info.getId(), set);
                loadedLists.add(info.withDomainCount(set.size()));
            }

            synchronized (stateLock) {
                lists.clear();
                lists.addAll(loadedLists);
                sets.clear();
                sets.putAll(loadedSets);
            }
            publish();
        }
    }

    private DomainSet readSet(File file) throws IOException {
        DomainSet.Builder builder = new DomainSet.Builder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8), 65536)) {
            StringBuilder buffer = new StringBuilder();
            String line;
            while ((line = BlocklistParser.readLine(reader, buffer)) != null) {
                String host = BlocklistParser.normalizeHost(line);
                if (host != null) builder.add(host);
            }
        }
        return builder.build();
    }

    //add, update

    /**
     * Downloads the list at the address and stores it. An address that is already in the list of lists is
     * downloaded again (an update). The list that was there before stays untouched if anything goes wrong.
     */
    public BlocklistInfo importList(String address) throws BlocklistException {
        String url = BlocklistParser.normalizeAddress(address);
        if (url == null) throw new BlocklistException(Error.INVALID_ADDRESS, null);

        synchronized (importLock) {
            String id = Long.toHexString(DomainSet.hash(url));

            boolean existing = false;
            int totalOthers = 0;
            int listCount;
            synchronized (stateLock) {
                listCount = lists.size();
                for (BlocklistInfo info : lists) {
                    if (info.getId().equals(id)) existing = true;
                    else totalOthers += info.getDomainCount();
                }
            }
            if (!existing && listCount >= MAX_LISTS) throw new BlocklistException(Error.TOO_MANY_LISTS, null);

            if (!directory.isDirectory() && !directory.mkdirs()) throw new BlocklistException(Error.STORAGE, null);

            File temporary = new File(directory, id + ".tmp");
            File target = fileFor(id);
            try {
                DomainSet.Builder builder = new DomainSet.Builder();
                BlocklistParser.Result result = download(url, temporary, builder, MAX_DOMAINS_TOTAL - totalOthers);
                if (result.looksLikeHtml) throw new BlocklistException(Error.NOT_A_LIST, null);
                DomainSet set = builder.build();
                if (set.isEmpty()) throw new BlocklistException(Error.NOT_A_LIST, null);

                //the new file replaces the old one only now, after it was read completely
                try {
                    Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING);
                } catch (IOException e) {
                    throw new BlocklistException(Error.STORAGE, e.getMessage());
                }

                String name = result.title != null ? result.title : fallbackName(url);
                BlocklistInfo info = new BlocklistInfo(id, url, name, set.size(), System.currentTimeMillis());

                List<BlocklistInfo> newLists = getLists();
                boolean replaced = false;
                for (int i = 0; i < newLists.size(); i++) {
                    if (newLists.get(i).getId().equals(id)) {
                        newLists.set(i, info);
                        replaced = true;
                    }
                }
                if (!replaced) newLists.add(info);

                try {
                    writeIndex(newLists);
                } catch (IOException | RuntimeException e) {
                    if (!existing) target.delete();
                    throw new BlocklistException(Error.STORAGE, e.getMessage());
                }

                synchronized (stateLock) {
                    lists.clear();
                    lists.addAll(newLists);
                    sets.put(id, set);
                }
                publish();
                return info;
            } finally {
                temporary.delete();
            }
        }
    }

    /** The title of the list, or the name of the file, or the host of the address. */
    private static String fallbackName(String url) {
        String file = UrlUtils.getFileNameFromUrl(url);
        return file.isEmpty() ? UrlUtils.getHostFromURL(url) : file;
    }

    private static final String[] REQUEST_HEADERS = {"User-Agent", "StreamBrowser", "Accept", "text/plain, */*"};

    /** Writes the host names of the list to {@code temporary} (one per line) and adds them to {@code builder}. */
    private BlocklistParser.Result download(String url, File temporary, DomainSet.Builder builder, int domainsLeft) throws BlocklistException {
        long deadline = System.currentTimeMillis() + MAX_DOWNLOAD_MS;
        int maxDomains = Math.min(MAX_DOMAINS_PER_LIST, domainsLeft);
        HttpURLConnection connection = null;
        try {
            String current = url;
            for (int redirects = 0; ; redirects++) {
                Map<String, String> headers = new HashMap<>();
                for (int i = 0; i < REQUEST_HEADERS.length; i += 2) headers.put(REQUEST_HEADERS[i], REQUEST_HEADERS[i + 1]);
                connection = UrlUtils.connectToUrl(current, headers);
                int code = connection.getResponseCode();

                //the connection follows redirects within http or within https, but not from http to https
                if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
                    String location = connection.getHeaderField("Location");
                    connection.disconnect();
                    connection = null;
                    if (location == null || redirects >= MAX_REDIRECTS) throw new BlocklistException(Error.DOWNLOAD_FAILED, "too many redirects");
                    current = UrlUtils.resolve(current, location);
                    if (!UrlUtils.isWebUrl(current)) throw new BlocklistException(Error.DOWNLOAD_FAILED, "bad redirect");
                    continue;
                }
                if (code != 200) throw new BlocklistException(Error.DOWNLOAD_FAILED, "HTTP " + code);
                break;
            }

            if (connection.getContentLengthLong() > MAX_DOWNLOAD_BYTES) throw new BlocklistException(Error.TOO_LARGE, null);

            int[] count = {0};
            try (InputStream in = new LimitedInputStream(connection.getInputStream(), MAX_DOWNLOAD_BYTES, deadline);
                 BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8), 65536);
                 BufferedWriter writer = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(temporary), StandardCharsets.UTF_8), 65536)) {

                return BlocklistParser.parse(reader, domain -> {
                    if (++count[0] > maxDomains) throw new LimitExceededException();
                    builder.add(domain);
                    try {
                        writer.write(domain);
                        writer.write('\n');
                    } catch (IOException e) {
                        throw new StorageException(e); //not a problem of the network
                    }
                });
            }
        } catch (LimitExceededException e) {
            throw new BlocklistException(Error.TOO_LARGE, null);
        } catch (StorageException e) {
            throw new BlocklistException(Error.STORAGE, e.getMessage());
        } catch (IOException e) {
            AppUtils.log("download of the block list failed: " + url, e);
            throw new BlocklistException(Error.DOWNLOAD_FAILED, e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    //remove

    /** Removes the list and its file. Does nothing if there is no list with this id. */
    public void removeList(String id) throws BlocklistException {
        synchronized (importLock) {
            List<BlocklistInfo> newLists = getLists();
            boolean found = false;
            for (int i = newLists.size() - 1; i >= 0; i--) {
                if (newLists.get(i).getId().equals(id)) {
                    newLists.remove(i);
                    found = true;
                }
            }
            if (!found) return;

            try {
                writeIndex(newLists);
            } catch (IOException | RuntimeException e) {
                throw new BlocklistException(Error.STORAGE, e.getMessage());
            }

            synchronized (stateLock) {
                lists.clear();
                lists.addAll(newLists);
                sets.remove(id);
            }
            fileFor(id).delete();
            publish();
        }
    }

    //storage

    private File fileFor(String id) {
        return new File(directory, id + ".txt");
    }

    /** Gives the host names of all lists to the ad blocker. Call while holding {@link #importLock}. */
    private void publish() {
        List<DomainSet> all;
        synchronized (stateLock) {
            all = new ArrayList<>(sets.values());
        }
        AdBlocker.setCustomDomains(DomainSet.merge(all));
    }

    private List<BlocklistInfo> readIndex() {
        File file = new File(directory, INDEX_FILE);
        if (!file.isFile()) return Collections.emptyList();

        List<BlocklistInfo> result = new ArrayList<>();
        try {
            String text = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);

            JSONArray array = new JSONObject(text).getJSONArray("lists");
            for (int i = 0; i < array.length(); i++) {
                JSONObject entry = array.getJSONObject(i);
                String id = entry.getString("id");
                if (!id.matches("[0-9a-f]{1,16}")) continue; //the id becomes a file name
                result.add(new BlocklistInfo(id, entry.getString("url"), entry.optString("name", id), 0, entry.optLong("updated", 0L)));
            }
        } catch (Exception e) {
            AppUtils.log("could not read the index of the block lists", e);
        }
        return result;
    }

    private void writeIndex(List<BlocklistInfo> infos) throws IOException {
        try {
            JSONArray array = new JSONArray();
            for (BlocklistInfo info : infos) {
                JSONObject entry = new JSONObject();
                entry.put("id", info.getId());
                entry.put("url", info.getUrl());
                entry.put("name", info.getName());
                entry.put("updated", info.getUpdated());
                array.put(entry);
            }
            JSONObject root = new JSONObject();
            root.put("version", 1);
            root.put("lists", array);

            if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("no storage");
            File temporary = new File(directory, INDEX_FILE + ".tmp");
            try (FileOutputStream out = new FileOutputStream(temporary)) {
                out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            }
            Files.move(temporary.toPath(), new File(directory, INDEX_FILE).toPath(), StandardCopyOption.REPLACE_EXISTING);
        } catch (org.json.JSONException e) {
            throw new IOException(e);
        }
    }

    //helpers

    /** The download is bigger than the limit, or the list has more host names than the limit. */
    private static class LimitExceededException extends IOException {
    }

    /** Writing the file failed (storage full), the network is fine. */
    private static class StorageException extends IOException {
        StorageException(IOException cause) {
            super(cause.getMessage(), cause);
        }
    }

    /** Stops a download that is too big or takes too long (a server that sends one byte every few seconds). */
    private static class LimitedInputStream extends FilterInputStream {

        private long remaining;

        private final long deadline;

        LimitedInputStream(InputStream in, long limit, long deadline) {
            super(in);
            this.remaining = limit;
            this.deadline = deadline;
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int read = read(one, 0, 1);
            return read < 0 ? -1 : (one[0] & 0xff);
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            if (System.currentTimeMillis() > deadline) throw new IOException("timeout");
            int read = super.read(buffer, offset, length);
            if (read > 0) {
                remaining -= read;
                if (remaining < 0) throw new LimitExceededException();
            }
            return read;
        }
    }

}
