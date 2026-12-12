import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.Clip;
import java.io.BufferedInputStream;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * MusicPlayer class
 * Plays looping background music using the javax.sound.sampled Clip API.
 * Only one track is ever playing at a time: calling play with a different
 * track name stops the current clip and starts the new one.
 *
 * @author Purdue CS
 * @version December 12, 2026
 */
public class MusicPlayer {

    // The clip currently looping, so it can be stopped when switching tracks.
    private Clip currentClip;

    // The name of the track currently loaded, so repeat calls to the same
    // track are ignored (the clip is already looping).
    private String currentTrack;

    // Base name of the audio files expected next to the class, e.g. "menu.wav".
    // A fresh stream is opened on every play so the file pointer always starts
    // at the beginning (a consumed stream would replay silence).

    /**
     * Starts looping the named track. If a different track is already
     * playing it is stopped first, so at most one sound is audible.
     * If the requested track is already playing, this is a no-op.
     *
     * @param track The base name of the audio file, e.g. "menu".
     */
    public void play(String track) {
        if (track.equals(currentTrack) && currentClip != null
                && currentClip.isRunning()) {
            return; // Already playing this track.
        }

        stopCurrent();

        try {
            InputStream in = new BufferedInputStream(
                    new FileInputStream(track + ".wav"));
            AudioInputStream stream = AudioSystem.getAudioInputStream(in);

            // A fresh clip each time so the loop starts from the top.
            Clip clip = AudioSystem.getClip();
            clip.open(stream);
            // Loop the whole clip indefinitely (LOOP_CONTINUOUSLY == -1).
            // The clip was just opened from a fresh stream, so playback
            // starts at the beginning of the track.
            clip.loop(Clip.LOOP_CONTINUOUSLY);
            currentClip = clip;
            currentTrack = track;
        } catch (Exception e) {
            // Missing or unreadable audio file: stay silent rather than
            // crashing the game.
            System.err.println("Could not start music: " + e.getMessage());
        }
    }

    /**
     * Stops all playback.
     */
    public void stop() {
        stopCurrent();
    }

    // Stops and releases the currently running clip, if any.
    private void stopCurrent() {
        if (currentClip != null) {
            currentClip.stop();
            currentClip.close();
            currentClip = null;
        }
        currentTrack = null;
    }
}
