package android.provider;
import android.net.Uri;import android.content.*;
public class DocumentsContract {
 public static class Document{public static String COLUMN_DISPLAY_NAME="name",COLUMN_DOCUMENT_ID="id";}
 public static String getTreeDocumentId(Uri u){return u.s;}
 public static Uri buildDocumentUriUsingTree(Uri u,String name){return Uri.parse(name);}
 public static Uri buildChildDocumentsUriUsingTree(Uri u,String name){return u;}
 public static Uri createDocument(ContentResolver cr,Uri u,String type,String name){return Uri.parse(name);}
}