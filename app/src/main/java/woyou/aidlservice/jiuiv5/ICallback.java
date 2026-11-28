package woyou.aidlservice.jiuiv5;

public interface ICallback extends android.os.IInterface {
    abstract static class Stub extends android.os.Binder implements ICallback {
        private static final String DESCRIPTOR = "woyou.aidlservice.jiuiv5.ICallback";
        static final int TRANSACTION_onRunResult = 1;
        static final int TRANSACTION_onReturnString = 2;
        static final int TRANSACTION_onRaiseException = 3;
        static final int TRANSACTION_onPrintResult = 4;

        public Stub() {
            attachInterface(this, DESCRIPTOR);
        }

        public static ICallback asInterface(android.os.IBinder obj) {
            if (obj == null) return null;
            android.os.IInterface iin = obj.queryLocalInterface(DESCRIPTOR);
            if (iin != null && iin instanceof ICallback) {
                return (ICallback) iin;
            }
            return new Proxy(obj);
        }

        @Override
        public android.os.IBinder asBinder() {
            return this;
        }

        @Override
        public boolean onTransact(int code, android.os.Parcel data, android.os.Parcel reply, int flags) throws android.os.RemoteException {
            switch (code) {
                case INTERFACE_TRANSACTION:
                    reply.writeString(DESCRIPTOR);
                    return true;
                case TRANSACTION_onRunResult:
                    data.enforceInterface(DESCRIPTOR);
                    onRunResult(data.readInt() != 0);
                    return true;
                case TRANSACTION_onReturnString:
                    data.enforceInterface(DESCRIPTOR);
                    onReturnString(data.readString());
                    return true;
                case TRANSACTION_onRaiseException:
                    data.enforceInterface(DESCRIPTOR);
                    onRaiseException(data.readInt(), data.readString());
                    return true;
                case TRANSACTION_onPrintResult:
                    data.enforceInterface(DESCRIPTOR);
                    onPrintResult(data.readInt(), data.readString());
                    return true;
            }
            return super.onTransact(code, data, reply, flags);
        }

        private static class Proxy implements ICallback {
            private final android.os.IBinder mRemote;
            Proxy(android.os.IBinder remote) { mRemote = remote; }
            @Override public android.os.IBinder asBinder() { return mRemote; }
            @Override public void onRunResult(boolean isSuccess) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(isSuccess ? 1 : 0);
                    mRemote.transact(TRANSACTION_onRunResult, _data, null, android.os.IBinder.FLAG_ONEWAY);
                } finally { _data.recycle(); }
            }
            @Override public void onReturnString(String result) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeString(result);
                    mRemote.transact(TRANSACTION_onReturnString, _data, null, android.os.IBinder.FLAG_ONEWAY);
                } finally { _data.recycle(); }
            }
            @Override public void onRaiseException(int code, String msg) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(code);
                    _data.writeString(msg);
                    mRemote.transact(TRANSACTION_onRaiseException, _data, null, android.os.IBinder.FLAG_ONEWAY);
                } finally { _data.recycle(); }
            }
            @Override public void onPrintResult(int code, String msg) throws android.os.RemoteException {
                android.os.Parcel _data = android.os.Parcel.obtain();
                try {
                    _data.writeInterfaceToken(DESCRIPTOR);
                    _data.writeInt(code);
                    _data.writeString(msg);
                    mRemote.transact(TRANSACTION_onPrintResult, _data, null, android.os.IBinder.FLAG_ONEWAY);
                } finally { _data.recycle(); }
            }
        }
    }

    void onRunResult(boolean isSuccess) throws android.os.RemoteException;
    void onReturnString(String result) throws android.os.RemoteException;
    void onRaiseException(int code, String msg) throws android.os.RemoteException;
    void onPrintResult(int code, String msg) throws android.os.RemoteException;
}
