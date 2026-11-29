import express from 'express';
import { GoogleGenAI } from '@google/genai';

const ai = new GoogleGenAI({
  apiKey: process.env.GEMINI_API_KEY,
  httpOptions: {
    headers: {
      'User-Agent': 'aistudio-build',
    },
  },
});

function hasAudioContainerHeader(bytes: Buffer, mimeType?: string): boolean {
  const mime = (mimeType || '').toLowerCase();
  if (mime.includes('wav') || mime.includes('mp3') || mime.includes('mpeg') || mime.includes('ogg')) {
    return true;
  }
  if (bytes.length >= 4) {
    const sig = bytes.subarray(0, 4).toString('ascii');
    if (sig === 'RIFF' || sig === 'OggS' || sig === 'fLaC' || sig.startsWith('ID3')) {
      return true;
    }
    if (bytes[0] === 0xff && (bytes[1] & 0xe0) === 0xe0) {
      return true;
    }
  }
  return false;
}

function wrapPcm16AsWav(pcmBytes: Buffer, sampleRate = 24000, numChannels = 1): Buffer {
  const dataSize = pcmBytes.byteLength;
  const header = Buffer.alloc(44);
  const bitsPerSample = 16;
  const byteRate = (sampleRate * numChannels * bitsPerSample) / 8;
  const blockAlign = (numChannels * bitsPerSample) / 8;

  header.write('RIFF', 0, 'ascii');
  header.writeUInt32LE(36 + dataSize, 4);
  header.write('WAVE', 8, 'ascii');
  header.write('fmt ', 12, 'ascii');
  header.writeUInt32LE(16, 16);
  header.writeUInt16LE(1, 20);
  header.writeUInt16LE(numChannels, 22);
  header.writeUInt32LE(sampleRate, 24);
  header.writeUInt32LE(byteRate, 28);
  header.writeUInt16LE(blockAlign, 32);
  header.writeUInt16LE(bitsPerSample, 34);
  header.write('data', 36, 'ascii');
  header.writeUInt32LE(dataSize, 40);

  return Buffer.concat([header, pcmBytes]);
}

export function registerApiRoutes(app: express.Express) {
  app.use(express.json({ limit: '50mb' }));

  // Endpoint to generate multi-chapter bedtime story JSON (1 to 5 photos)
  app.post('/api/story/generate', async (req, res) => {
    try {
      if (!process.env.GEMINI_API_KEY) {
        return res.status(500).json({ error: 'GEMINI_API_KEY is not configured in the server environment.' });
      }

      const { descriptions, tone, narrator, childName, themeTag } = req.body;
      if (!descriptions || !Array.isArray(descriptions) || descriptions.length < 1 || descriptions.length > 5) {
        return res.status(400).json({ error: 'Between 1 and 5 photo descriptions are required.' });
      }

      const roleNames = ['Character / Setup', 'Sidekick / Journey', 'Setting / Discovery', 'Gentle Moment', 'Cozy Conclusion'];
      const photoLines = descriptions
        .map((desc: string, idx: number) => `Photo ${idx + 1} (${roleNames[idx] || `Moment ${idx + 1}`}): "${desc}"`)
        .join('\n');

      const prompt = `You are a master children's bedtime storyteller.
Using the following ${descriptions.length} photo description${descriptions.length === 1 ? '' : 's'} from a family camera roll, weave a soothing, calm, ${descriptions.length}-chapter bedtime story tailored for young children (ages 2-7).
Tone: ${tone === 'whimsical' ? 'Whimsical & Magical' : 'Calming & Sleepy'}
Setting / Theme: ${themeTag || 'Cozy Bedtime'}
Narrator style: ${narrator}
Child's Name (if provided): ${childName || 'Little Dreamer'}

${photoLines}

Return a JSON object with:
- title: string (magical bedtime title)
- characterSummary: string (1 sentence summary of heroes)
- chapters: array of exactly ${descriptions.length} object${descriptions.length === 1 ? '' : 's'}, each containing:
  - chapterNumber: integer (1 to ${descriptions.length})
  - title: string (chapter title)
  - narrative: string (3-4 paragraphs of gentle, rhythmic bedtime prose with soft rhymes and sleepy cadences)
  - moral: string (1 sentence soothing takeaway)
  - photoIndex: integer (0 to ${descriptions.length - 1} corresponding to the photo)
`;

      const response = await ai.models.generateContent({
        model: 'gemini-3.5-flash-lite',
        contents: prompt,
        config: {
          responseMimeType: 'application/json',
          systemInstruction: 'You are a warm, gentle bedtime storyteller for children. Output strict JSON matching the requested schema.',
        },
      });

      const text = response.text;
      if (!text) {
        throw new Error('No text generated from story prompt.');
      }

      const storyData = JSON.parse(text);
      return res.json(storyData);
    } catch (error: any) {
      console.error('Error generating story:', error);
      return res.status(500).json({ error: error.message || 'Failed to generate story' });
    }
  });

  // Endpoint to generate neural TTS audio using gemini-3.8-flash-lite-tts
  app.post('/api/story/tts', async (req, res) => {
    try {
      if (!process.env.GEMINI_API_KEY) {
        return res.status(500).json({ error: 'GEMINI_API_KEY is not configured in the server environment.' });
      }

      const { text, voiceName } = req.body;
      if (!text) {
        return res.status(400).json({ error: 'Text is required for TTS.' });
      }

      const VALID_VOICES = ['Kore', 'Puck', 'Fenrir', 'Zephyr', 'Aoede', 'Charon', 'Leda', 'Orus'];
      const rawVoice = typeof voiceName === 'string' ? voiceName.trim() : '';
      const matchedVoice = VALID_VOICES.find(
        (v) => v.toLowerCase() === rawVoice.toLowerCase() || rawVoice.toLowerCase().includes(v.toLowerCase())
      );
      const vName = matchedVoice || 'Kore';

      const response = await ai.models.generateContent({
        model: 'gemini-3.8-flash-lite-tts',
        contents: [
          {
            role: 'user',
            parts: [
              {
                text: String(text),
                speechMetadata: {
                  style: 'Very slow, calm, soothing, gentle whispered bedtime lullaby storyteller for young children',
                },
              },
            ],
          },
        ],
        config: {
          responseModalities: ['AUDIO'],
          speechConfig: {
            voiceConfig: {
              prebuiltVoiceConfig: { voiceName: vName },
            },
          },
        },
      });

      const inlineData = response.candidates?.[0]?.content?.parts?.find(
        (p) => Boolean(p.inlineData?.data)
      )?.inlineData;
      const base64Audio = inlineData?.data;
      if (!base64Audio) {
        throw new Error('No audio generated from TTS.');
      }

      const rawBytes = Buffer.from(base64Audio, 'base64');
      const mimeType = inlineData?.mimeType || '';
      if (hasAudioContainerHeader(rawBytes, mimeType)) {
        return res.json({ audioWavBase64: base64Audio });
      }

      const rateMatch = mimeType.match(/rate=(\d+)/i);
      const sampleRate = rateMatch ? Number(rateMatch[1]) : 24000;
      const wavBuffer = wrapPcm16AsWav(rawBytes, sampleRate, 1);
      return res.json({ audioWavBase64: wavBuffer.toString('base64') });
    } catch (error: any) {
      console.error('Error generating TTS:', error);
      return res.status(500).json({ error: error.message || 'Failed to generate speech' });
    }
  });
}
