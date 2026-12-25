package ch.andreskonrad.torenta.bittorrent.service;

public class DownloadAlreadyExistsException extends IllegalStateException {

    public DownloadAlreadyExistsException(String message) {
        super(message);
    }
}
