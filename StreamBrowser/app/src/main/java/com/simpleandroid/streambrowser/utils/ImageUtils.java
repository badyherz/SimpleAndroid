package com.simpleandroid.streambrowser.utils;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.widget.ImageView;

import androidx.collection.LruCache;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import com.simpleandroid.streambrowser.R;
import com.simpleandroid.streambrowser.utils.async.Async;

public class ImageUtils {

    private static LruCache<String, Bitmap> BITMAP_CACHE;

    /** Pictures that could not be loaded, with the time of the failure. They are tried again after a while. */
    private static Map<String, Long> NOT_FOUND;

    private static final long RETRY_AFTER_MS = 2 * 60 * 1000L;

    public static synchronized void initializeBitmapCache() {
        if (BITMAP_CACHE != null) {
            return;
        }

        int maxKb = (int) (Runtime.getRuntime().maxMemory() / 1024);
        BITMAP_CACHE = new LruCache<String, Bitmap>(maxKb / 8) { //sized in kilobytes
            @Override
            protected int sizeOf(String key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };

        NOT_FOUND = Collections.synchronizedMap(new HashMap<>());
    }

    /**
     * Loads a picture into the image view. The view is tagged with the url so a late result is not shown in a
     * view that was recycled for another list item in the meantime.
     */
    public static void setImageViewFromUrl(ImageView imageView, String url, int placeholder, int sampleSize) {
        imageView.setImageResource(placeholder);
        imageView.setTag(R.id.tag_image_url, url);

        if (url == null) {
            return;
        }
        Long failedAt = NOT_FOUND.get(url);
        if (failedAt != null) {
            if (System.currentTimeMillis() - failedAt < RETRY_AFTER_MS) return;
            NOT_FOUND.remove(url);
        }

        Bitmap cached = BITMAP_CACHE.get(url);
        if (cached != null) {
            imageView.setImageBitmap(cached);
            return;
        }

        Async.execute(
                () -> getBitmapFromUrl(url, sampleSize),
                (loadedBitmap) -> {
                    if (loadedBitmap == null) {
                        NOT_FOUND.put(url, System.currentTimeMillis());
                        return;
                    }
                    BITMAP_CACHE.put(url, loadedBitmap);
                    if (url.equals(imageView.getTag(R.id.tag_image_url))) {
                        imageView.setImageBitmap(loadedBitmap);
                    }
                },
                5000L
        );
    }

    private static Bitmap getBitmapFromUrl(String url, int sampleSize) {
        try (InputStream stream = new URL(url).openStream()) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = Math.max(1, sampleSize);
            return BitmapFactory.decodeStream(stream, null, options);
        } catch (IOException e) {
            AppUtils.log("getBitmapFromUrl(" + url + ")", e);
        }
        return null;
    }

    public static byte[] bytesFromBitmap(Bitmap bitmap) {
        if (bitmap == null) return null;
        ByteArrayOutputStream stream = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream);
        return stream.toByteArray();
    }

    public static Bitmap bitmapFromBytes(byte[] imageByte) {
        if (imageByte == null) return null;
        return BitmapFactory.decodeByteArray(imageByte, 0, imageByte.length);
    }

}
