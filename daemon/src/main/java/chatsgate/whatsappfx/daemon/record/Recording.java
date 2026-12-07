package chatsgate.whatsappfx.daemon.record;

import datapotter.datahelper.Data;

/**
 * One recorded call and where its files are: {@code stem} is the file name without extension, the same locally (under calls/ in
 * the data folder) and on the drive (in {@code driveDir}, the attachment folder of the chat), so the audio and the transcript of a
 * call sit side by side. Kept as {@code <stem>.json} under calls/. Deleting the audio for privacy clears {@code local} and
 * {@code drive} and sets {@code deleted}; the transcripts stay.
 */
@Data
public final class Recording extends Recording_A {

    String callId;
    String account;
    String chat;
    String contact;
    long startedAt;
    double seconds;
    String stem;
    String driveDir;
    String local;
    String drive;
    String audioType;
    String transcript;
    String driveTranscript;
    boolean deleted;
    long deletedAt;
}
