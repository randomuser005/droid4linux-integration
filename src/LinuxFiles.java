package io.github.randomuser005.droid4linux.integration;

import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.LocalSocket;
import android.net.LocalSocketAddress;
import android.os.*;
import android.os.storage.StorageManager;
import android.provider.DocumentsProvider;
import android.provider.DocumentsContract.Document;
import android.provider.DocumentsContract.Root;
import android.system.ErrnoException;
import android.system.OsConstants;
import android.webkit.MimeTypeMap;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.json.*;

public final class LinuxFiles extends DocumentsProvider {
    static final String AUTHORITY="io.github.randomuser005.droid4linux.integration.files";
    private static final String[] DOC={Document.COLUMN_DOCUMENT_ID,Document.COLUMN_DISPLAY_NAME,
        Document.COLUMN_MIME_TYPE,Document.COLUMN_SIZE,Document.COLUMN_LAST_MODIFIED,Document.COLUMN_FLAGS};
    private static final String[] ROOT={Root.COLUMN_ROOT_ID,Root.COLUMN_DOCUMENT_ID,Root.COLUMN_TITLE,
        Root.COLUMN_ICON,Root.COLUMN_FLAGS};
    private Handler io;
    @Override public boolean onCreate() {
        HandlerThread worker=new HandlerThread("Linux file reads");
        worker.start();
        io=new Handler(worker.getLooper());
        return true;
    }
    static byte[] request(String op,String id,long offset,int size) throws IOException {
        return request(op,id,offset,Integer.toString(size));
    }
    static byte[] request(String op,String id,long offset,String size) throws IOException {
        if (!id.matches("[a-zA-Z0-9_-]{1,6000}")) throw new IOException("Invalid document");
        try (LocalSocket socket=new LocalSocket()) {
            socket.connect(new LocalSocketAddress("droid4linux.files",LocalSocketAddress.Namespace.ABSTRACT));
            socket.setSoTimeout(5000);
            if (socket.getPeerCredentials().getUid()!=2000 && socket.getPeerCredentials().getUid()!=0)
                throw new IOException("Not the shell service");
            String query=op+" "+id+" "+offset+" "+size+"\n";
            socket.getOutputStream().write(query.getBytes(StandardCharsets.US_ASCII));
            DataInputStream in=new DataInputStream(socket.getInputStream());
            int n=in.readInt();
            if(n<0 || n>8388608) throw new FileNotFoundException();
            byte[] result=new byte[n];
            in.readFully(result);
            return result;
        }
    }
    static JSONArray list(String id) throws IOException, JSONException {
        return new JSONArray(new String(request("list",id,0,0),StandardCharsets.UTF_8));
    }
    private JSONObject info(String id) throws FileNotFoundException {
        try {
            if(id.equals("root")) return new JSONObject().put("id","root").put("name",getContext().getString(R.string.folders)).put("dir",true);
            return new JSONObject(new String(request("stat",id,0,0),StandardCharsets.UTF_8));
        } catch(Exception e) { throw new FileNotFoundException(); }
    }
    @Override public Cursor queryRoots(String[] projection) {
        MatrixCursor rows=new MatrixCursor(projection==null ? ROOT : projection);
        rows.newRow().add(Root.COLUMN_ROOT_ID,"root").add(Root.COLUMN_DOCUMENT_ID,"root")
            .add(Root.COLUMN_TITLE,getContext().getString(R.string.folders))
            .add(Root.COLUMN_ICON,R.drawable.logo).add(Root.COLUMN_FLAGS,Root.FLAG_LOCAL_ONLY | Root.FLAG_SUPPORTS_CREATE);
        return rows;
    }
    private void add(MatrixCursor rows,JSONObject value) {
        String name=value.optString("name");
        boolean dir=value.optBoolean("dir");
        String extension=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        String mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension);
        int flags=0;
        if(value.optBoolean("write")) {
            flags=dir ? Document.FLAG_DIR_SUPPORTS_CREATE : Document.FLAG_SUPPORTS_WRITE;
            if(!value.optBoolean("top")) flags|=Document.FLAG_SUPPORTS_RENAME|Document.FLAG_SUPPORTS_DELETE;
        }
        rows.newRow().add(Document.COLUMN_DOCUMENT_ID,value.optString("id"))
            .add(Document.COLUMN_DISPLAY_NAME,name)
            .add(Document.COLUMN_MIME_TYPE,dir ? Document.MIME_TYPE_DIR : mime==null ? "application/octet-stream" : mime)
            .add(Document.COLUMN_SIZE,dir ? null : value.optLong("size"))
            .add(Document.COLUMN_LAST_MODIFIED,value.optLong("mtime")).add(Document.COLUMN_FLAGS,flags);
    }
    @Override public Cursor queryDocument(String id,String[] projection) throws FileNotFoundException {
        MatrixCursor rows=new MatrixCursor(projection==null ? DOC : projection);
        add(rows,info(id));
        return rows;
    }
    @Override public Cursor queryChildDocuments(String parent,String[] projection,String sort) throws FileNotFoundException {
        MatrixCursor rows=new MatrixCursor(projection==null ? DOC : projection);
        try {
            JSONArray entries=list(parent);
            for(int i=0;i<entries.length();i++) add(rows,entries.getJSONObject(i));
        } catch(Exception e) { throw new FileNotFoundException("Linux share unavailable"); }
        return rows;
    }
    @Override public boolean isChildDocument(String parent,String document) {
        try {
            info(document);
            if ("root".equals(parent)) return !"root".equals(document);
            String p=decode(parent), d=decode(document);
            return d.startsWith(p+"\0");
        } catch(Exception e) { return false; }
    }
    private static String decode(String id) {
        return new String(android.util.Base64.decode(id,android.util.Base64.URL_SAFE),StandardCharsets.UTF_8);
    }
    private static String encode(byte[] bytes,int len) {
        return android.util.Base64.encodeToString(bytes,0,len,android.util.Base64.URL_SAFE|android.util.Base64.NO_WRAP|android.util.Base64.NO_PADDING);
    }
    private String change(String action,String id,String name) throws FileNotFoundException {
        try {
            byte[] bytes=name.getBytes(StandardCharsets.UTF_8);
            return new String(request(action,id,0,encode(bytes,bytes.length)),StandardCharsets.US_ASCII);
        } catch(IOException e) { throw new FileNotFoundException(); }
    }
    @Override public String createDocument(String parent,String mime,String name) throws FileNotFoundException {
        return change(Document.MIME_TYPE_DIR.equals(mime) ? "mkdir" : "create",parent,name);
    }
    @Override public String renameDocument(String id,String name) throws FileNotFoundException {
        return change("rename",id,name);
    }
    @Override public void deleteDocument(String id) throws FileNotFoundException { change("delete",id,"delete"); }

    @Override public ParcelFileDescriptor openDocument(String id,String mode,CancellationSignal signal) throws FileNotFoundException {
        JSONObject metadata=info(id);
        boolean writable=mode.contains("w");
        if(metadata.optBoolean("dir") || (writable && !metadata.optBoolean("write"))) throw new FileNotFoundException();
        final boolean append=mode.contains("a");
        final long[] length={metadata.optLong("size")};
        try {
            if(writable && (mode.contains("t") || mode.equals("w"))) {
                request("truncate",id,0,0);
                length[0]=0;
            }
            return getContext().getSystemService(StorageManager.class).openProxyFileDescriptor(
                (ParcelFileDescriptor.parseMode(mode)&ParcelFileDescriptor.MODE_READ_WRITE),new ProxyFileDescriptorCallback() {
                @Override public long onGetSize() { return length[0]; }
                @Override public int onRead(long offset,int size,byte[] output) throws ErrnoException {
                    try {
                        byte[] chunk=request("read",id,offset,Math.min(size,262144));
                        if (chunk.length>size) throw new IOException();
                        System.arraycopy(chunk,0,output,0,chunk.length);
                        return chunk.length;
                    } catch(IOException e) { throw new ErrnoException("read",OsConstants.EIO); }
                }
                @Override public int onWrite(long offset,int size,byte[] input) throws ErrnoException {
                    if(!writable) throw new ErrnoException("write",OsConstants.EACCES);
                    try {
                        if(size==0) return 0;
                        if(append) offset=length[0];
                        request("write",id,offset,encode(input,size));
                        length[0]=Math.max(offset+size,length[0]);
                        return size;
                    } catch(IOException e) { throw new ErrnoException("write",OsConstants.EIO); }
                }
                @Override public void onFsync() {}
                @Override public void onRelease() {}
            },io);
        } catch(IOException e) { throw new FileNotFoundException(); }
    }
}
