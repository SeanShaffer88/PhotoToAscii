package com.seanshaffer.phototoascii;

import android.content.*;
import android.database.*;
import android.graphics.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Read-only grants for app-created PNGs, with no arbitrary-path access. */
public final class ResultProvider extends ContentProvider {
    @Override public boolean onCreate(){return true;}
    File resolve(Uri uri) throws FileNotFoundException {
        if(uri.getPathSegments().size()!=1)throw new FileNotFoundException();
        String name=uri.getLastPathSegment();
        if(name==null||!name.matches("[0-9a-f-]{36}\\.png"))throw new FileNotFoundException();
        File file=new File(new File(getContext().getCacheDir(),"exports"),name);
        if(!file.isFile())throw new FileNotFoundException();
        return file;
    }
    @Override public String getType(Uri uri){return "image/png";}
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        if(!"r".equals(mode))throw new FileNotFoundException("Read-only export");
        return ParcelFileDescriptor.open(resolve(uri),ParcelFileDescriptor.MODE_READ_ONLY);
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String order){
        try{
            File f=resolve(uri);
            String[] columns=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;
            MatrixCursor result=new MatrixCursor(columns);Object[] row=new Object[columns.length];
            for(int i=0;i<columns.length;i++){if(OpenableColumns.DISPLAY_NAME.equals(columns[i]))row[i]="photo-ascii.png";else if(OpenableColumns.SIZE.equals(columns[i]))row[i]=f.length();}
            result.addRow(row);return result;
        }catch(FileNotFoundException e){return null;}
    }
    @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
    @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
