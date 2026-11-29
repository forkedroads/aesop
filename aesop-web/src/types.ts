export type PhotoRole = 'Character' | 'Sidekick' | 'Setting' | 'Moment' | 'Dream';

export interface SelectedPhoto {
  id: string;
  url: string;
  label: string;
  timestamp: string;
  role: PhotoRole;
  detectionTag?: string;
}

export interface PhotoAnalysisState {
  status: 'queued' | 'analyzing' | 'completed' | 'paused';
  description: string;
  keywords: string[];
  role: PhotoRole;
}

export interface StoryChapter {
  chapterNumber: number;
  title: string;
  narrative: string;
  moral: string;
  photoIndex: number;
}

export interface BedtimeStory {
  id: string;
  title: string;
  tone: 'calming' | 'whimsical';
  androidTone?: string;
  themeTag?: string;
  narrator: string;
  characterSummary: string;
  chapters: StoryChapter[];
  photos: string[];
  photoCount?: number;
  approvedDescriptions?: string[];
  sentItems?: string[];
  neverSentItems?: string[];
  isFavorite?: boolean;
  offlineCached?: boolean;
  createdAt: string;
  durationMinutes: number;
}
