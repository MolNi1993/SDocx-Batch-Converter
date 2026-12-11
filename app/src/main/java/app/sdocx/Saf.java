package app.sdocx;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.provider.OpenableColumns;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Storage Access Framework helpers. */
final class Saf {
    private Saf() {}

    static final class Child {
        final String docId;
        final String name;
        final boolean dir;

        Child(String docId, String name, boolean dir) {
            this.docId = docId;
            this.name = name;
            this.dir = dir;
        }
    }

    static String displayName(Context ctx, Uri uri) {
        try (Cursor c = ctx.getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        } catch (RuntimeException ignored) {
            // fall through
        }
        String last = uri.getLastPathSegment();
        if (last == null) return ctx.getString(R.string.file_fallback);
        int slash = last.lastIndexOf('/');
        return slash >= 0 ? last.substring(slash + 1) : last;
    }

    static String displayNameOf(ContentResolver cr, Uri uri, String fallback) {
        try (Cursor c = cr.query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        }
        return fallback;
    }

    /** Human readable location of a tree URI, e.g. "Internal storage/Documents/Notes". */
    static String describeTree(Context ctx, Uri tree) {
        try {
            String id = DocumentsContract.getTreeDocumentId(tree);
            int colon = id.indexOf(':');
            String volume = colon >= 0 ? id.substring(0, colon) : id;
            String path = colon >= 0 ? id.substring(colon + 1) : "";
            String root = "primary".equalsIgnoreCase(volume) ? ctx.getString(R.string.storage_internal) : volume;
            if (tree.getAuthority() != null && !tree.getAuthority().contains("externalstorage")) {
                root = tree.getAuthority().contains("downloads") ? ctx.getString(R.string.storage_downloads) : root;
            }
            return path.isEmpty() ? root : root + "/" + path;
        } catch (RuntimeException e) {
            return tree.toString();
        }
    }

    static String treeName(Context ctx, Uri tree) {
        String d = describeTree(ctx, tree);
        int slash = d.lastIndexOf('/');
        return slash >= 0 ? d.substring(slash + 1) : d;
    }

    static Map<String, Child> children(ContentResolver cr, Uri tree, String parentDocId) {
        Map<String, Child> out = new HashMap<>();
        Uri childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId);
        try (Cursor c = cr.query(childrenUri, new String[]{
                Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE},
                null, null, null)) {
            if (c == null) return out;
            while (c.moveToNext()) {
                String id = c.getString(0);
                String name = c.getString(1);
                String mime = c.getString(2);
                if (id == null || name == null) continue;
                out.put(name, new Child(id, name, Document.MIME_TYPE_DIR.equals(mime)));
            }
        }
        return out;
    }

    /** One file discovered while scanning an input folder. */
    static final class Found {
        final Uri uri;
        final String name;
        final String relDir;

        Found(Uri uri, String name, String relDir) {
            this.uri = uri;
            this.name = name;
            this.relDir = relDir;
        }
    }

    interface Cancel { boolean isCancelled(); }

    static void scan(ContentResolver cr, Uri tree, String docId, String relDir, String ext,
                     boolean recursive, List<Found> out, Cancel cancel, int depth) {
        if (cancel.isCancelled() || depth > 40) return;
        Map<String, Child> kids = children(cr, tree, docId);
        java.util.List<Child> sorted = new java.util.ArrayList<>(kids.values());
        sorted.sort((a, b) -> a.name.compareToIgnoreCase(b.name));
        for (Child k : sorted) {
            if (k.dir) {
                if (recursive) {
                    scan(cr, tree, k.docId, relDir.isEmpty() ? k.name : relDir + "/" + k.name,
                            ext, true, out, cancel, depth + 1);
                }
            } else if (k.name.toLowerCase(Locale.ROOT).endsWith(ext)) {
                out.add(new Found(DocumentsContract.buildDocumentUriUsingTree(tree, k.docId), k.name, relDir));
            }
        }
    }
}
