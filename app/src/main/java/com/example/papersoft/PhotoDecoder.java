package com.example.papersoft;

import android.content.ContentResolver;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;

import androidx.exifinterface.media.ExifInterface;

import java.io.IOException;
import java.io.InputStream;

final class PhotoDecoder {
    private PhotoDecoder() {}

    static Bitmap decode(ContentResolver resolver, Uri uri, int maxEdge) throws IOException {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        try (InputStream input = resolver.openInputStream(uri)) {
            BitmapFactory.decodeStream(input, null, options);
        }

        int longestEdge = Math.max(options.outWidth, options.outHeight);
        if (longestEdge <= 0) throw new IOException("Could not read image dimensions");

        options.inJustDecodeBounds = false;
        options.inSampleSize = 1;
        while (longestEdge / options.inSampleSize > maxEdge) options.inSampleSize *= 2;

        Matrix orientation = orientation(resolver, uri, options.outMimeType);
        Bitmap bitmap;
        try (InputStream input = resolver.openInputStream(uri)) {
            bitmap = BitmapFactory.decodeStream(input, null, options);
        }
        if (bitmap == null) throw new IOException("Could not decode image");
        if (orientation.isIdentity()) return bitmap;

        Bitmap upright = Bitmap.createBitmap(bitmap, 0, 0,
                bitmap.getWidth(), bitmap.getHeight(), orientation, true);
        if (bitmap != upright) bitmap.recycle();
        return upright;
    }

    private static Matrix orientation(ContentResolver resolver, Uri uri, String mimeType) {
        Matrix result = new Matrix();
        if (mimeType == null || !ExifInterface.isSupportedMimeType(mimeType)) return result;

        try (InputStream input = resolver.openInputStream(uri)) {
            if (input == null) return result;
            ExifInterface exif = new ExifInterface(input);
            // AndroidX expresses all EXIF orientations as an optional horizontal flip, then rotation.
            if (exif.isFlipped()) result.setScale(-1f, 1f);
            result.postRotate(exif.getRotationDegrees());
        } catch (IOException ignored) {
            // Readable photos without readable metadata keep their stored orientation.
        }
        return result;
    }
}
