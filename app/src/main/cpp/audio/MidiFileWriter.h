#pragma once
#include <string>
#include <vector>
#include <algorithm>
#include "ScheduledMidiEvent.h"

struct MidiExportEvent {
    double beat;
    int note;
    float velocity;
    bool isOn;
    bool operator<(const MidiExportEvent& other) const {
        return beat < other.beat;
    }
};

// Simplistic MIDI File Writer
class MidiFileWriter {
public:
    static bool write(const std::string& path, 
                      const std::vector<std::vector<MidiExportEvent>>& tracksEvents,
                      double bpm) {
        FILE* file = fopen(path.c_str(), "wb");
        if (!file) return false;

        // Write Chunk "MThd"
        fwrite("MThd", 1, 4, file);
        write32(file, 6); // header size
        write16(file, 1); // Format 1 (multi-track)
        write16(file, tracksEvents.size());
        int ticksPerQuarter = 480;
        write16(file, ticksPerQuarter); // Ticks per quarter note

        for (const auto& events : tracksEvents) {
            // Memory buffer for track data
            std::vector<uint8_t> trk;
            
            // Default Tempo Meta Event in Track 0? We can put it in all tracks for simplicity
            // or just let it be. Let's add Tempo
            int microSecPerQuarter = 60000000 / bpm;
            trk.push_back(0x00); // delta 0
            trk.push_back(0xFF); // Meta
            trk.push_back(0x51); // Tempo
            trk.push_back(0x03); // Length 3
            trk.push_back((microSecPerQuarter >> 16) & 0xFF);
            trk.push_back((microSecPerQuarter >> 8) & 0xFF);
            trk.push_back(microSecPerQuarter & 0xFF);

            double lastBeat = 0.0;
            for (const auto& ev : events) {
                double beatDelta = ev.beat - lastBeat;
                if (beatDelta < 0.0) beatDelta = 0.0;
                lastBeat = ev.beat;

                int deltaTicks = static_cast<int>(beatDelta * ticksPerQuarter);
                writeVarLen(trk, deltaTicks);

                if (ev.isOn) {
                    trk.push_back(0x90);
                    trk.push_back(ev.note & 0x7F);
                    trk.push_back(static_cast<uint8_t>(ev.velocity * 127.0f) & 0x7F);
                } else {
                    trk.push_back(0x80);
                    trk.push_back(ev.note & 0x7F);
                    trk.push_back(0); // velocity 0
                }
            }
            
            // End of track MTrk
            writeVarLen(trk, 0);
            trk.push_back(0xFF);
            trk.push_back(0x2F);
            trk.push_back(0x00);

            fwrite("MTrk", 1, 4, file);
            write32(file, trk.size());
            fwrite(trk.data(), 1, trk.size(), file);
        }

        fclose(file);
        return true;
    }

private:
    static void write32(FILE* f, uint32_t v) {
        uint8_t b[4] = {
            (uint8_t)((v >> 24) & 0xFF),
            (uint8_t)((v >> 16) & 0xFF),
            (uint8_t)((v >> 8) & 0xFF),
            (uint8_t)(v & 0xFF)
        };
        fwrite(b, 1, 4, f);
    }
    
    static void write16(FILE* f, uint16_t v) {
        uint8_t b[2] = {
            (uint8_t)((v >> 8) & 0xFF),
            (uint8_t)(v & 0xFF)
        };
        fwrite(b, 1, 2, f);
    }
    
    static void writeVarLen(std::vector<uint8_t>& buf, uint32_t val) {
        uint32_t buffer = val & 0x7f;
        while ((val >>= 7)) {
            buffer <<= 8;
            buffer |= ((val & 0x7f) | 0x80);
        }
        while (true) {
            buf.push_back(buffer & 0xff);
            if (buffer & 0x80)
                buffer >>= 8;
            else
                break;
        }
    }
};
