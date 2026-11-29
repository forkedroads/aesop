export type PromptApiStatus = 'available' | 'downloadable' | 'downloading' | 'unavailable';

export interface OnDeviceCapabilityReport {
  supported: boolean;
  status: PromptApiStatus;
  apiDetected: 'LanguageModel' | 'window.ai.languageModel' | 'none';
  reason?: string;
}

interface LanguageModelSession {
  prompt: (input: unknown) => Promise<string>;
  destroy: () => void;
}

interface LanguageModelApi {
  availability: (options?: {
    expectedInputs?: Array<{ type: string; languages?: string[] }>;
    expectedOutputs?: Array<{ type: string; languages?: string[] }>;
  }) => Promise<string>;
  create: (options?: {
    expectedInputs?: Array<{ type: string; languages?: string[] }>;
    expectedOutputs?: Array<{ type: string; languages?: string[] }>;
    monitor?: (m: EventTarget) => void;
  }) => Promise<LanguageModelSession>;
}

function getLanguageModelApi(): { api: LanguageModelApi | null; source: OnDeviceCapabilityReport['apiDetected'] } {
  const g = globalThis as unknown as {
    LanguageModel?: LanguageModelApi;
    ai?: { languageModel?: LanguageModelApi };
  };
  if (g.LanguageModel && typeof g.LanguageModel.availability === 'function') {
    return { api: g.LanguageModel, source: 'LanguageModel' };
  }
  if (g.ai?.languageModel && typeof g.ai.languageModel.availability === 'function') {
    return { api: g.ai.languageModel, source: 'window.ai.languageModel' };
  }
  return { api: null, source: 'none' };
}

export async function checkOnDeviceMultimodalSupport(): Promise<OnDeviceCapabilityReport> {
  const { api, source } = getLanguageModelApi();
  if (!api) {
    return {
      supported: false,
      status: 'unavailable',
      apiDetected: 'none',
      reason: 'Chrome Built-in AI Prompt API (LanguageModel) is not exposed in this browser.',
    };
  }

  try {
    const rawAvailability = await api.availability({
      expectedInputs: [{ type: 'text', languages: ['en'] }, { type: 'image' }],
      expectedOutputs: [{ type: 'text', languages: ['en'] }],
    });

    if (rawAvailability === 'no' || rawAvailability === 'unavailable') {
      return {
        supported: false,
        status: 'unavailable',
        apiDetected: source,
        reason: 'This device or browser profile does not support multimodal Gemini Nano image input.',
      };
    }

    if (rawAvailability === 'after-download' || rawAvailability === 'downloadable') {
      return { supported: true, status: 'downloadable', apiDetected: source };
    }

    if (rawAvailability === 'downloading') {
      return { supported: true, status: 'downloading', apiDetected: source };
    }

    return { supported: true, status: 'available', apiDetected: source };
  } catch (err) {
    return {
      supported: false,
      status: 'unavailable',
      apiDetected: source,
      reason: err instanceof Error ? err.message : 'Multimodal image input check failed on this device.',
    };
  }
}

export async function createMultimodalVisionSession(
  onDownloadProgress?: (pct: number) => void
): Promise<LanguageModelSession> {
  const { api } = getLanguageModelApi();
  if (!api) {
    throw new Error('Chrome Built-in AI Prompt API is not available.');
  }

  return api.create({
    expectedInputs: [{ type: 'text', languages: ['en'] }, { type: 'image' }],
    expectedOutputs: [{ type: 'text', languages: ['en'] }],
    monitor(m: EventTarget) {
      m.addEventListener('downloadprogress', (event: Event) => {
        const e = event as unknown as { loaded?: number; total?: number };
        if (onDownloadProgress && typeof e.loaded === 'number' && typeof e.total === 'number' && e.total > 0) {
          onDownloadProgress(Math.min(100, Math.round((e.loaded / e.total) * 100)));
        }
      });
    },
  });
}

export async function analyzePhotoOnDevice(
  session: LanguageModelSession,
  imageSrc: string,
  roleLabel: string
): Promise<{ description: string; keywords: string[] }> {
  const img = new Image();
  if (!imageSrc.startsWith('data:') && !imageSrc.startsWith('blob:')) {
    img.crossOrigin = 'anonymous';
  }
  img.src = imageSrc;
  await new Promise<void>((resolve, reject) => {
    img.onload = () => resolve();
    img.onerror = () => reject(new Error('Could not decode local image for on-device analysis.'));
  });

  const rawText = await session.prompt([
    {
      role: 'user',
      content: [
        {
          type: 'text',
          value: `Look closely at this family photo (assigned story role: ${roleLabel}). Output valid JSON only with two keys: "description" (2 warm, sensory sentences describing the subjects, colors, and mood for a children's bedtime story) and "keywords" (array of 3 short 1-2 word visual tags).`,
        },
        { type: 'image', value: img },
      ],
    },
  ]);

  try {
    const cleaned = rawText.replace(/```json|```/g, '').trim();
    const parsed = JSON.parse(cleaned) as { description?: string; keywords?: string[] };
    if (parsed.description) {
      return {
        description: parsed.description,
        keywords: Array.isArray(parsed.keywords) ? parsed.keywords.slice(0, 4) : [roleLabel.toLowerCase(), 'warm light'],
      };
    }
  } catch {
    // Plain text fallback if model returned prose instead of JSON
  }

  return {
    description: rawText.trim(),
    keywords: [roleLabel.toLowerCase(), 'family memory', 'bedtime'],
  };
}
