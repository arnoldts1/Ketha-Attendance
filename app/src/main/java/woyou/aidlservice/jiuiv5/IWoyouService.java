package woyou.aidlservice.jiuiv5;

public interface IWoyouService extends android.os.IInterface {
    abstract static class Stub extends android.os.Binder implements IWoyouService {
        private static final String DESCRIPTOR = "woyou.aidlservice.jiuiv5.IWoyouService";
        static final int TRANSACTION_printerInit = 4;
        static final int TRANSACTION_setFontSize = 10;
        static final int TRANSACTION_printText = 11;
        static final int TRANSACTION_printTextWithFont = 12;
        static final int TRANSACTION_printOriginalText = 13;
        static final int TRANSACTION_setAlignment = 16;
        static final int TRANSACTION_lineWrap = 17;
        static final int TRANSACTION_sendRAWData = 18;
        static final int TRANSACTION_printBitmap = 20;
        static final int TRANSACTION_cutPaper = 21;
        static final int TRANSACTION_getPrinterPaper = 22;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static IWoyouService asInterface(android.os.IBinder obj) {
            if (obj == null) return null;
            android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin != null && iin instanceof IWoyouService) {
                return (IWoyouService) iin;
            }
            return new Proxy(obj);
        }

        @Override
        public android.os.IBinder asBinder() {
            return this;
        }

        private static class Proxy implements IWoyouService {
            private final android.os.IBinder mRemote;
            Proxy(android.os.IBinder remote) { mRemote = remote; }
            @Override public android.os.IBinder asBinder() { return mRemote; }

            @Override public void printerInit(ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printerInit, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printText(String text, ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(text);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printText, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printOriginalText(String text, ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(text);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printOriginalText, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void setAlignment(int alignment, ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(alignment);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_setAlignment, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void lineWrap(int n, ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(n);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_lineWrap, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void sendRAWData(byte[] data, ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeByteArray(data);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_sendRAWData, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void printBitmap(android.graphics.Bitmap bitmap, ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    if (bitmap != null) {
                        _data.writeInt(1);
                        bitmap.writeToParcel(_data, 0);
                    } else {
                        _data.writeInt(0);
                    }
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_printBitmap, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }

            @Override public void cutPaper(ICallback callback) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                android.os.Parcel _reply = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeStrongBinder(callback != null ? callback.asBinder() : null);
                    mRemote.transact(TRANSACTION_cutPaper, _data, _reply, 0);
                    _reply.readException();
                } finally { _reply.recycle(); _data.recycle(); }
            }
        }
    }

    void printerInit(ICallback callback) throws android.os.RemoteException;
    void printText(String text, ICallback callback) throws android.os.RemoteException;
    void printOriginalText(String text, ICallback callback) throws android.os.RemoteException;
    void setAlignment(int alignment, ICallback callback) throws android.os.RemoteException;
    void lineWrap(int n, ICallback callback) throws android.os.RemoteException;
    void sendRAWData(byte[] data, ICallback callback) throws android.os.RemoteException;
    void printBitmap(android.graphics.Bitmap bitmap, ICallback callback) throws android.os.RemoteException;
    void cutPaper(ICallback callback) throws android.os.RemoteException;
}
