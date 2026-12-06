package com.simpleandroid.streambrowser.screens.stream;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.MutableLiveData;

public class StreamViewModel extends AndroidViewModel {

    public StreamViewModel(@NonNull Application application) {
        super(application);
    }

    //request stream (cast)

    private final MutableLiveData<StreamRequest> streamRequest = new MutableLiveData<>();

    public MutableLiveData<StreamRequest> getStreamRequest() {
        return streamRequest;
    }

    public void play(StreamRequest streamRequest) {
        this.streamRequest.setValue(streamRequest);
    }

    //info stream

    private Stream infoStream = null;

    public void setInfoStream(Stream stream) {
        infoStream = stream;
    }

    public Stream getInfoStream() {
        return infoStream;
    }

}
