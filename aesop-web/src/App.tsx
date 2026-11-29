import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  AlertCircle,
  ArrowRight,
  BookOpen,
  Camera,
  Check,
  Heart,
  LogOut,
  Moon,
  Pause,
  Play,
  RefreshCw,
  Shield,
  Sparkles,
  Trees,
  Wand2,
  X,
} from 'lucide-react';
import {
  linkWithPopup,
  onAuthStateChanged,
  signInAnonymously,
  signInWithPopup,
  signOut,
  User as FirebaseUser,
} from 'firebase/auth';
import {
  collection,
  deleteDoc,
  doc,
  onSnapshot,
  serverTimestamp,
  setDoc,
} from 'firebase/firestore';
import { auth, db, googleProvider } from './firebase';
import { useOnlineStatus } from './hooks/useOnlineStatus';
import { cacheAudioBuffer, getCachedAudioBuffer } from './utils/idb';
import {
  handleFirestoreError,
  OperationType,
  testFirestoreConnection,
} from './utils/firestoreErrors';
import {
  analyzePhotoOnDevice,
  checkOnDeviceMultimodalSupport,
  createMultimodalVisionSession,
  OnDeviceCapabilityReport,
} from './utils/onDeviceVision';
import {
  BedtimeStory,
  PhotoAnalysisState,
  PhotoRole,
  SelectedPhoto,
  StoryChapter,
} from './types';
import { StepRoutingPill } from './components/StepRoutingPill';
import { PWAInstallButton } from './components/PWAInstallButton';
import { DreamRoomPlayer } from './components/DreamRoomPlayer';

const SAMPLE_MEMORIES: SelectedPhoto[] = [
  {
    id: 'sample-1',
    url: '/src/assets/images/sample_puppy_bubbles_1795852480846.jpg',
    label: 'Golden Puppy & Bubbles',
    timestamp: '4:15 PM',
    role: 'Sidekick',
    detectionTag: 'Pet Detected',
  },
  {
    id: 'sample-2',
    url: '/src/assets/images/sample_treehouse_lantern_1795852482218.jpg',
    label: 'Twilight Treehouse Fort',
    timestamp: '6:30 PM',
    role: 'Setting',
    detectionTag: 'Warm Dusk',
  },
  {
    id: 'sample-3',
    url: '/src/assets/images/sample_bedtime_tent_1795852482191.jpg',
    label: 'Blanket Tent & Bear',
    timestamp: '7:45 PM',
    role: 'Character',
    detectionTag: 'Cozy Scene',
  },
  {
    id: 'sample-4',
    url: '/src/assets/images/sample_stargazing_camp_1795852482955.jpg',
    label: 'Starlit Lantern Camp',
    timestamp: '8:10 PM',
    role: 'Setting',
    detectionTag: 'Night Sky',
  },
];

const THEME_TAGS = [
  { id: 'Enchanted Forest', label: 'Enchanted Forest' },
  { id: 'Starry Slumber', label: 'Starry Slumber' },
  { id: 'Cozy Cottage', label: 'Cozy Cottage' },
  { id: 'Moonlit Meadow', label: 'Moonlit Meadow' },
];

const NARRATOR_OPTIONS = [
  { value: 'Kore', label: 'Gentle Mom (Kore)' },
  { value: 'Puck', label: 'Warm Storyteller (Puck)' },
  { value: 'Fenrir', label: 'Soft Baritone (Fenrir)' },
  { value: 'Zephyr', label: 'Quiet Whisper (Zephyr)' },
];

const MAX_PHOTOS = 5;
const ROLE_ORDER: PhotoRole[] = ['Character', 'Sidekick', 'Setting', 'Moment', 'Dream'];

export default function App() {
  const [currentUser, setCurrentUser] = useState<FirebaseUser | null>(null);
  const [localGuestMode, setLocalGuestMode] = useState(false);
  const [authLoading, setAuthLoading] = useState(true);

  const [activeTab, setActiveTab] = useState<'stories' | 'create' | 'bedtime'>('stories');
  const [step, setStep] = useState<number>(1);

  // Step 2: Camera Roll & Sequence Tray
  const [uploadedRoll, setUploadedRoll] = useState<SelectedPhoto[]>([]);
  const [selectedPhotos, setSelectedPhotos] = useState<SelectedPhoto[]>([]);

  // Step 3: On-Device Chrome Built-in AI Analysis
  const [capabilityReport, setCapabilityReport] = useState<OnDeviceCapabilityReport | null>(null);
  const [needsUserDownloadGesture, setNeedsUserDownloadGesture] = useState(false);
  const [modelDownloadPct, setModelDownloadPct] = useState<number | null>(null);
  const [analyzing, setAnalyzing] = useState(false);
  const [isPaused, setIsPaused] = useState(false);
  const isPausedRef = useRef(false);
  const [analysisStates, setAnalysisStates] = useState<PhotoAnalysisState[]>([]);
  const [analysisProgressPct, setAnalysisProgressPct] = useState(0);

  // Step 4: Review & Personalize
  const [storyTone, setStoryTone] = useState<'calming' | 'whimsical'>('calming');
  const [themeTag, setThemeTag] = useState<string>('Enchanted Forest');
  const [narratorVoice, setNarratorVoice] = useState('Kore');
  const [childName, setChildName] = useState('Little Explorer');

  // Step 5: Writing Story & TTS Synthesis
  const [writingMilestone, setWritingMilestone] = useState(0);
  const [writingPercent, setWritingPercent] = useState(0);
  const [earlyPeekChapter, setEarlyPeekChapter] = useState<StoryChapter | null>(null);
  const [writingError, setWritingError] = useState<string | null>(null);

  // Step 6: Dream Room Playback
  const [activePlaybackStory, setActivePlaybackStory] = useState<BedtimeStory | null>(null);
  const [currentChapterIndex, setCurrentChapterIndex] = useState(0);
  const [isPlaying, setIsPlaying] = useState(false);
  const [audioCurrentSec, setAudioCurrentSec] = useState(0);
  const [audioDurationSec, setAudioDurationSec] = useState(45);
  const [lullabyEnabled, setLullabyEnabled] = useState(true);
  const [sleepTimerMinutes, setSleepTimerMinutes] = useState<number | null>(null);
  const [sleepTimerRemainingSec, setSleepTimerRemainingSec] = useState<number | null>(null);

  // Library & UI Feedback
  const [savedStories, setSavedStories] = useState<BedtimeStory[]>([]);
  const [loadingStories, setLoadingStories] = useState(false);
  const [syncError, setSyncError] = useState<string | null>(null);
  const [authError, setAuthError] = useState<string | null>(null);
  const [storyPendingDelete, setStoryPendingDelete] = useState<BedtimeStory | null>(null);
  const [toastMessage, setToastMessage] = useState<string | null>(null);

  const isOnline = useOnlineStatus();

  // Audio Refs
  const audioContextRef = useRef<AudioContext | null>(null);
  const activeSourceRef = useRef<AudioBufferSourceNode | null>(null);
  const activeBufferRef = useRef<AudioBuffer | null>(null);
  const playbackStartedAtRef = useRef<number>(0);
  const playbackOffsetRef = useRef<number>(0);
  const progressRafRef = useRef<number | null>(null);
  const lullabyGainRef = useRef<GainNode | null>(null);
  const lullabyTimerRef = useRef<number | null>(null);
  const sleepTimerIntervalRef = useRef<number | null>(null);
  const playRequestSeqRef = useRef<number>(0);

  const showToast = (msg: string) => {
    setToastMessage(msg);
  };

  useEffect(() => {
    if (!toastMessage) return;
    const t = window.setTimeout(() => setToastMessage(null), 3500);
    return () => window.clearTimeout(t);
  }, [toastMessage]);

  type LocalStoryMetaMap = Record<string, { isFavorite?: boolean; photos?: string[] }>;

  const getLocalMetaKey = (uid?: string | null) =>
    uid ? `photo_story_local_meta_${uid}` : 'photo_story_local_meta_guest';

  const readLocalStoryMeta = (uid?: string | null): LocalStoryMetaMap => {
    try {
      const raw = localStorage.getItem(getLocalMetaKey(uid));
      return raw ? (JSON.parse(raw) as LocalStoryMetaMap) : {};
    } catch {
      return {};
    }
  };

  const writeLocalStoryMeta = (
    uid: string | null | undefined,
    storyId: string,
    patch: { isFavorite?: boolean; photos?: string[] }
  ) => {
    try {
      const current = readLocalStoryMeta(uid);
      current[storyId] = { ...(current[storyId] || {}), ...patch };
      localStorage.setItem(getLocalMetaKey(uid), JSON.stringify(current));
    } catch {
      // Ignore quota errors on local thumbnail cache
    }
  };

  const parseTimestampMs = (val: unknown): number => {
    if (!val) return 0;
    if (typeof val === 'number') return val;
    if (typeof val === 'string') {
      const parsed = Date.parse(val);
      return Number.isNaN(parsed) ? 0 : parsed;
    }
    if (typeof val === 'object' && val !== null) {
      const maybeTs = val as { toMillis?: () => number; seconds?: number };
      if (typeof maybeTs.toMillis === 'function') return maybeTs.toMillis();
      if (typeof maybeTs.seconds === 'number') return maybeTs.seconds * 1000;
    }
    return 0;
  };

  const toAndroidStoryRecordPayload = (
    story: BedtimeStory,
    uid: string,
    approvedDescriptions: string[] = []
  ) => {
    const chapterStrings = (story.chapters || [])
      .slice(0, 10)
      .map((ch) =>
        `${ch.title ? `${ch.title}\n\n` : ''}${ch.narrative}${ch.moral ? `\n\n${ch.moral}` : ''}`
          .trim()
          .slice(0, 4000)
      )
      .filter((s) => s.length > 0);

    const fullBody = (chapterStrings.join('\n\n') || story.characterSummary || story.title)
      .trim()
      .slice(0, 40000);

    const safeTitle = (story.title || 'Moonlight Memories').trim().slice(0, 200) || 'Moonlight Memories';
    const safeSummary = (story.characterSummary || '').trim().slice(0, 600);
    const safeVoice = (story.narrator || 'Kore').trim().slice(0, 60) || 'Kore';
    const safeDescriptions = (approvedDescriptions.length > 0
      ? approvedDescriptions
      : story.approvedDescriptions || []
    )
      .slice(0, 5)
      .map((d) => String(d).slice(0, 4000));

    const safePlaceNames = story.themeTag ? [story.themeTag.slice(0, 200)] : [];
    const safePhotoCount = Math.min(
      5,
      Math.max(1, Math.round(story.photoCount || story.photos?.length || 3))
    );
    const safeDurationSeconds = Math.min(
      1800,
      Math.max(0, Math.round((story.durationMinutes || 4) * 60))
    );

    const toneValue =
      story.androidTone &&
      ['EXCITING', 'BEDTIME', 'SILLY', 'BRAVE', 'CALM', 'LIGHT_SPOOKY'].includes(story.androidTone)
        ? story.androidTone
        : story.tone === 'whimsical'
        ? 'EXCITING'
        : 'BEDTIME';

    return {
      userId: uid,
      title: safeTitle,
      body: fullBody,
      summary: safeSummary,
      chapters: chapterStrings,
      approvedDescriptions: safeDescriptions,
      placeNames: safePlaceNames,
      ageBand: '3-5',
      tone: toneValue,
      length: 'BEDTIME_5_MIN',
      voice: safeVoice,
      accent: 'EN_US',
      status: 'ready',
      sentItems: story.sentItems || ['On-device photo descriptions', 'Story tone', 'Narrator voice'],
      neverSentItems: story.neverSentItems || ['Raw photos', 'EXIF metadata', 'GPS coordinates'],
      mapsGroundingUsed: false,
      photoCount: safePhotoCount,
      durationSeconds: safeDurationSeconds,
      createdAt: serverTimestamp(),
      updatedAt: serverTimestamp(),
    };
  };

  const normalizeFirestoreStory = (
    id: string,
    raw: Record<string, unknown>,
    localMeta: LocalStoryMetaMap
  ): BedtimeStory & { _sortMs: number } => {
    const rawCreated = raw.createdAt ?? raw.created_at ?? raw.timestamp;
    const sortMs = parseTimestampMs(rawCreated);
    const createdAtIso = sortMs > 0 ? new Date(sortMs).toISOString() : new Date().toISOString();

    const rawChapters = Array.isArray(raw.chapters) ? raw.chapters : [];
    let chapters: StoryChapter[] = rawChapters
      .map((ch, idx): StoryChapter | null => {
        if (typeof ch === 'string') {
          const trimmed = ch.trim();
          if (!trimmed) return null;
          const lines = trimmed.split('\n').map((l) => l.trim()).filter(Boolean);
          const hasShortTitle = lines.length > 1 && lines[0].length <= 80;
          return {
            chapterNumber: idx + 1,
            title: hasShortTitle ? lines[0].replace(/^Chapter\s*\d+[:.\-\s]*/i, '').trim() || `Chapter ${idx + 1}` : `Chapter ${idx + 1}`,
            narrative: hasShortTitle ? lines.slice(1).join('\n\n') : trimmed,
            moral: '',
            photoIndex: idx % MAX_PHOTOS,
          };
        }
        const c = (typeof ch === 'object' && ch !== null ? ch : {}) as Record<string, unknown>;
        return {
          chapterNumber: typeof c.chapterNumber === 'number' ? c.chapterNumber : idx + 1,
          title: typeof c.title === 'string' && c.title ? c.title : `Chapter ${idx + 1}`,
          narrative:
            typeof c.narrative === 'string'
              ? c.narrative
              : typeof c.text === 'string'
              ? c.text
              : typeof c.content === 'string'
              ? c.content
              : '',
          moral: typeof c.moral === 'string' ? c.moral : '',
          photoIndex: typeof c.photoIndex === 'number' ? c.photoIndex : idx % MAX_PHOTOS,
        };
      })
      .filter((c): c is StoryChapter => c !== null && (c.narrative.length > 0 || c.title.length > 0));

    if (chapters.length === 0 && typeof raw.body === 'string' && raw.body.trim().length > 0) {
      const paragraphs = raw.body
        .trim()
        .split(/\n{2,}/)
        .map((p) => p.trim())
        .filter(Boolean);
      if (paragraphs.length <= 1) {
        chapters = [
          {
            chapterNumber: 1,
            title: typeof raw.title === 'string' && raw.title ? raw.title : 'Bedtime Tale',
            narrative: raw.body.trim(),
            moral: '',
            photoIndex: 0,
          },
        ];
      } else {
        const chunkSize = Math.max(1, Math.ceil(paragraphs.length / 3));
        for (let i = 0; i < paragraphs.length; i += chunkSize) {
          const chIdx = chapters.length;
          chapters.push({
            chapterNumber: chIdx + 1,
            title: `Chapter ${chIdx + 1}`,
            narrative: paragraphs.slice(i, i + chunkSize).join('\n\n'),
            moral: '',
            photoIndex: chIdx % MAX_PHOTOS,
          });
        }
      }
    }

    const rawPhotos = Array.isArray(raw.photos)
      ? raw.photos
      : Array.isArray(raw.photoUrls)
      ? raw.photoUrls
      : [];
    const remotePhotos = rawPhotos.filter((p): p is string => typeof p === 'string');
    const cachedMeta = localMeta[id];
    const photos = remotePhotos.length > 0 ? remotePhotos : cachedMeta?.photos || [];

    const rawTone = String(raw.tone ?? raw.storyTone ?? 'BEDTIME').toUpperCase();
    const tone: 'calming' | 'whimsical' =
      rawTone === 'EXCITING' ||
      rawTone === 'SILLY' ||
      rawTone === 'BRAVE' ||
      rawTone === 'LIGHT_SPOOKY' ||
      rawTone === 'WHIMSICAL'
        ? 'whimsical'
        : 'calming';

    const durationMinutes =
      typeof raw.durationSeconds === 'number'
        ? Math.max(1, Math.round(raw.durationSeconds / 60))
        : typeof raw.durationMinutes === 'number'
        ? raw.durationMinutes
        : 4;

    const rawPlaceNames = Array.isArray(raw.placeNames)
      ? raw.placeNames.filter((p): p is string => typeof p === 'string')
      : [];
    const rawDescriptions = Array.isArray(raw.approvedDescriptions)
      ? raw.approvedDescriptions.filter((d): d is string => typeof d === 'string')
      : [];

    return {
      id,
      title:
        typeof raw.title === 'string' && raw.title
          ? raw.title
          : typeof raw.storyTitle === 'string' && raw.storyTitle
          ? raw.storyTitle
          : 'Moonlight Memories',
      tone,
      androidTone: rawTone,
      themeTag:
        typeof raw.themeTag === 'string'
          ? raw.themeTag
          : rawPlaceNames[0],
      narrator:
        typeof raw.voice === 'string' && raw.voice
          ? raw.voice
          : typeof raw.narrator === 'string' && raw.narrator
          ? raw.narrator
          : typeof raw.narratorVoice === 'string' && raw.narratorVoice
          ? raw.narratorVoice
          : 'Kore',
      characterSummary:
        typeof raw.summary === 'string' && raw.summary
          ? raw.summary
          : typeof raw.characterSummary === 'string' && raw.characterSummary
          ? raw.characterSummary
          : 'A gentle bedtime tale crafted from your family memories.',
      chapters,
      photos,
      photoCount:
        typeof raw.photoCount === 'number'
          ? raw.photoCount
          : Math.max(1, photos.length || 3),
      approvedDescriptions: rawDescriptions,
      isFavorite: Boolean(cachedMeta?.isFavorite ?? raw.isFavorite),
      offlineCached: Boolean(raw.offlineCached),
      createdAt: createdAtIso,
      durationMinutes,
      _sortMs: sortMs,
    };
  };

  // Boot Firestore connection validation + Auth state
  useEffect(() => {
    testFirestoreConnection();
    const unsub = onAuthStateChanged(auth, (user) => {
      setCurrentUser(user);
      if (user) {
        setLocalGuestMode(false);
        setAuthError(null);
      }
      setAuthLoading(false);
    });
    return () => unsub();
  }, []);

  // Load Firestore stories when authenticated, or localStorage stories in local Guest fallback
  useEffect(() => {
    setSyncError(null);
    if (!currentUser) {
      if (localGuestMode) {
        try {
          const raw = localStorage.getItem('photo_story_guest_library');
          setSavedStories(raw ? (JSON.parse(raw) as BedtimeStory[]) : []);
        } catch {
          setSavedStories([]);
        }
      } else {
        setSavedStories([]);
      }
      return;
    }

    setLoadingStories(true);
    const storiesPath = `users/${currentUser.uid}/stories`;
    const storiesCol = collection(db, storiesPath);
    const unsub = onSnapshot(
      storiesCol,
      (snapshot) => {
        const localMeta = readLocalStoryMeta(currentUser.uid);
        const list: Array<BedtimeStory & { _sortMs: number }> = [];
        snapshot.forEach((d) => {
          list.push(normalizeFirestoreStory(d.id, d.data() as Record<string, unknown>, localMeta));
        });
        list.sort((a, b) => b._sortMs - a._sortMs);
        setSavedStories(list.map(({ _sortMs: _ignored, ...story }) => story));
        setLoadingStories(false);
      },
      (err) => {
        setLoadingStories(false);
        const msg = err instanceof Error ? err.message : String(err);
        setSyncError(
          msg.toLowerCase().includes('permission')
            ? `Firestore permission denied on "${storiesPath}" in project photo-story-5bff5. Ensure Firestore security rules allow signed-in users to read their own stories.`
            : `Unable to sync stories from photo-story-5bff5: ${msg}`
        );
        try {
          handleFirestoreError(err, OperationType.LIST, storiesPath);
        } catch {
          // Structured error logged by handleFirestoreError; surfaced cleanly via syncError banner
        }
      }
    );
    return () => unsub();
  }, [currentUser, localGuestMode]);

  const cameraRollItems = useMemo(
    () => [...uploadedRoll, ...SAMPLE_MEMORIES],
    [uploadedRoll]
  );

  const migrateLocalGuestStoriesToCloud = async (uid: string) => {
    try {
      const raw = localStorage.getItem('photo_story_guest_library');
      if (!raw) return;
      const guestStories = JSON.parse(raw) as BedtimeStory[];
      if (!Array.isArray(guestStories) || guestStories.length === 0) return;

      for (const story of guestStories) {
        const safeId = story.id.replace(/[^a-zA-Z0-9_-]/g, '_').slice(0, 128);
        const payload = toAndroidStoryRecordPayload(story, uid, story.approvedDescriptions);
        await setDoc(doc(db, 'users', uid, 'stories', safeId), payload);
        writeLocalStoryMeta(uid, safeId, {
          isFavorite: story.isFavorite,
          photos: (story.photos || []).map((u) =>
            u.startsWith('data:') && u.length > 150000 ? '' : u
          ),
        });
      }
      localStorage.removeItem('photo_story_guest_library');
    } catch (err) {
      console.warn('Could not migrate local guest stories:', err);
    }
  };

  // Auth Actions
  const handleGoogleSignIn = async () => {
    setAuthError(null);
    googleProvider.setCustomParameters({ prompt: 'select_account' });

    try {
      let signedInUser: FirebaseUser;
      if (currentUser && currentUser.isAnonymous) {
        try {
          const linked = await linkWithPopup(currentUser, googleProvider);
          signedInUser = linked.user;
        } catch (linkErr: unknown) {
          const code = (linkErr as { code?: string })?.code;
          if (code === 'auth/credential-already-in-use' || code === 'auth/email-already-in-use') {
            const res = await signInWithPopup(auth, googleProvider);
            signedInUser = res.user;
          } else {
            throw linkErr;
          }
        }
      } else {
        const res = await signInWithPopup(auth, googleProvider);
        signedInUser = res.user;
      }

      await migrateLocalGuestStoriesToCloud(signedInUser.uid);
      showToast('Signed in with Google. Mobile and web stories are now synced.');
    } catch (err: unknown) {
      console.error('Google Sign-In failed:', err);
      const code = (err as { code?: string })?.code;
      const host = window.location.hostname;
      if (code === 'auth/unauthorized-domain') {
        setAuthError(
          `Domain "${host}" is not authorized in Firebase project photo-story-5bff5. Add it under Authentication → Settings → Authorized domains in Firebase Console.`
        );
        showToast('Domain not authorized in Firebase Console.');
      } else if (code === 'auth/operation-not-allowed') {
        setAuthError(
          'Google Sign-In is not enabled in Firebase project photo-story-5bff5. Enable Google under Authentication → Sign-in method in Firebase Console.'
        );
        showToast('Enable Google Sign-In in Firebase Console.');
      } else if (code === 'auth/popup-blocked') {
        setAuthError(
          'Sign-in popup was blocked by your browser (common inside an embedded preview iframe). Allow popups for aistudio.google.com in Chrome’s address bar, or open the app directly in a new tab.'
        );
        showToast('Popup blocked. Allow popups or open in a new tab.');
      } else if (code === 'auth/popup-closed-by-user' || code === 'auth/cancelled-popup-request') {
        showToast('Google Sign-In cancelled.');
      } else {
        const msg = err instanceof Error ? err.message : 'Google Sign-In failed.';
        setAuthError(msg);
        showToast('Could not complete Google Sign-In.');
      }
    }
  };

  const handleGuestSignIn = async () => {
    setAuthError(null);
    try {
      await signInAnonymously(auth);
      showToast('Continuing in Guest mode.');
    } catch {
      setLocalGuestMode(true);
      showToast('Guest session active on this device.');
    }
  };

  const handleSignOut = async () => {
    setAuthError(null);
    setSyncError(null);
    if (currentUser) {
      await signOut(auth);
    }
    setLocalGuestMode(false);
    showToast('Signed out.');
  };

  // Step 2: Photo Selection
  const handlePhotoUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const files = e.target.files;
    if (!files) return;

    Array.from(files).forEach((file, idx) => {
      const reader = new FileReader();
      reader.onload = (ev) => {
        const dataUrl = ev.target?.result;
        if (typeof dataUrl !== 'string') return;
        const newPhoto: SelectedPhoto = {
          id: `upload-${Date.now()}-${idx}`,
          url: dataUrl,
          label: file.name.replace(/\.[^/.]+$/, '') || 'Family Photo',
          timestamp: new Date().toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' }),
          role: ROLE_ORDER[Math.min(MAX_PHOTOS - 1, selectedPhotos.length + idx)],
          detectionTag: 'Camera Roll',
        };
        setUploadedRoll((prev) => [newPhoto, ...prev]);
        setSelectedPhotos((prev) => (prev.length < MAX_PHOTOS ? [...prev, newPhoto] : prev));
      };
      reader.readAsDataURL(file);
    });
    e.target.value = '';
  };

  const togglePhotoSelection = (photo: SelectedPhoto) => {
    const exists = selectedPhotos.some((p) => p.id === photo.id);
    if (exists) {
      setSelectedPhotos((prev) =>
        prev
          .filter((p) => p.id !== photo.id)
          .map((p, idx) => ({ ...p, role: ROLE_ORDER[idx] }))
      );
    } else if (selectedPhotos.length < MAX_PHOTOS) {
      const assignedRole = ROLE_ORDER[selectedPhotos.length];
      setSelectedPhotos((prev) => [...prev, { ...photo, role: assignedRole }]);
    } else {
      showToast('You have selected up to 5 photos. Remove one slot to swap.');
    }
  };

  const removePhotoSlot = (index: number) => {
    setSelectedPhotos((prev) =>
      prev
        .filter((_, idx) => idx !== index)
        .map((p, idx) => ({ ...p, role: ROLE_ORDER[idx] }))
    );
  };

  // Step 3: Strict On-Device Chrome Built-in AI Analysis
  const startPhotoAnalysis = async () => {
    if (selectedPhotos.length === 0 || selectedPhotos.length > MAX_PHOTOS) return;
    setStep(3);
    setCapabilityReport(null);
    setNeedsUserDownloadGesture(false);
    setModelDownloadPct(null);
    setIsPaused(false);
    isPausedRef.current = false;
    setAnalysisProgressPct(8);
    setAnalysisStates(
      selectedPhotos.map((_, i) => ({
        status: 'queued',
        description: '',
        keywords: [],
        role: ROLE_ORDER[i],
      }))
    );

    const report = await checkOnDeviceMultimodalSupport();
    setCapabilityReport(report);

    if (!report.supported) {
      setAnalyzing(false);
      return;
    }

    if (report.status === 'downloadable') {
      setNeedsUserDownloadGesture(true);
      setAnalyzing(false);
      return;
    }

    await runSequentialOnDeviceExtraction();
  };

  const runSequentialOnDeviceExtraction = async () => {
    setNeedsUserDownloadGesture(false);
    setAnalyzing(true);
    setAnalysisProgressPct(15);

    try {
      const session = await createMultimodalVisionSession((pct) => {
        setModelDownloadPct(pct);
      });

      const workingStates: PhotoAnalysisState[] = selectedPhotos.map((_, i) => ({
        status: 'queued',
        description: '',
        keywords: [],
        role: ROLE_ORDER[i],
      }));

      const total = Math.max(1, selectedPhotos.length);
      for (let i = 0; i < selectedPhotos.length; i++) {
        while (isPausedRef.current) {
          await new Promise((r) => setTimeout(r, 250));
        }

        workingStates[i] = { ...workingStates[i], status: 'analyzing' };
        setAnalysisStates([...workingStates]);
        setAnalysisProgressPct(15 + Math.round(((i + 0.35) / total) * 80));

        const extracted = await analyzePhotoOnDevice(
          session,
          selectedPhotos[i].url,
          ROLE_ORDER[i]
        );

        workingStates[i] = {
          status: 'completed',
          description: extracted.description,
          keywords: extracted.keywords,
          role: ROLE_ORDER[i],
        };
        setAnalysisStates([...workingStates]);
        setAnalysisProgressPct(15 + Math.round(((i + 1) / total) * 80));
      }

      session.destroy();
      setAnalysisProgressPct(100);
      setAnalyzing(false);

      window.setTimeout(() => {
        setStep(4);
      }, 650);
    } catch (err) {
      console.error('On-device Prompt API session failed:', err);
      setAnalyzing(false);
      setCapabilityReport({
        supported: false,
        status: 'unavailable',
        apiDetected: capabilityReport?.apiDetected || 'none',
        reason:
          err instanceof Error
            ? err.message
            : 'On-device Gemini Nano multimodal session could not initialize on this device.',
      });
    }
  };

  const togglePauseAnalysis = () => {
    const next = !isPaused;
    setIsPaused(next);
    isPausedRef.current = next;
  };

  // Step 4 -> 5: Generate Bedtime Story & Neural TTS Audio
  const craftBedtimeStory = async () => {
    setStep(5);
    setWritingError(null);
    setEarlyPeekChapter(null);
    setWritingMilestone(1);
    setWritingPercent(18);

    try {
      const descriptions = analysisStates.map((s) => s.description);

      const storyRes = await fetch('/api/story/generate', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          descriptions,
          tone: storyTone,
          narrator: narratorVoice,
          childName,
          themeTag,
        }),
      });

      if (!storyRes.ok) {
        const errBody = await storyRes.json().catch(() => ({}));
        throw new Error(errBody.error || 'Story generation failed.');
      }

      const storyJson = await storyRes.json();
      const chapters: StoryChapter[] = storyJson.chapters || [];
      if (chapters.length > 0) {
        setEarlyPeekChapter(chapters[0]);
      }

      setWritingMilestone(2);
      setWritingPercent(48);

      const storyId = `story_${Date.now()}`;
      const photoUrls = selectedPhotos.map((p) => p.url);

      setWritingMilestone(3);
      setWritingPercent(65);

      let cachedTtsCount = 0;
      let lastTtsError: string | null = null;
      for (let i = 0; i < chapters.length; i++) {
        try {
          const ttsRes = await fetch('/api/story/tts', {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify({
              text: chapters[i].narrative,
              voiceName: narratorVoice,
            }),
          });

          if (ttsRes.ok) {
            const ttsJson = await ttsRes.json();
            if (ttsJson.audioWavBase64) {
              const binaryString = atob(ttsJson.audioWavBase64);
              const bytes = new Uint8Array(binaryString.length);
              for (let b = 0; b < binaryString.length; b++) {
                bytes[b] = binaryString.charCodeAt(b);
              }
              await cacheAudioBuffer(storyId, i, bytes.buffer);
              cachedTtsCount++;
            }
          } else {
            const errBody = await ttsRes.json().catch(() => ({}));
            lastTtsError = errBody.error || `TTS HTTP ${ttsRes.status}`;
            console.warn(`TTS narration failed for chapter ${i + 1}:`, lastTtsError);
          }
        } catch (ttsErr) {
          lastTtsError = ttsErr instanceof Error ? ttsErr.message : String(ttsErr);
          console.warn(`TTS narration skipped for chapter ${i + 1}:`, ttsErr);
        }
        setWritingPercent(72 + Math.round(((i + 1) / Math.max(1, chapters.length)) * 22));
      }

      if (cachedTtsCount === 0 && chapters.length > 0 && lastTtsError) {
        showToast(`Voice narration failed (${lastTtsError}). Will retry on playback.`);
      }

      const newStory: BedtimeStory = {
        id: storyId,
        title: storyJson.title || 'Moonlight Memories',
        tone: storyTone,
        androidTone: storyTone === 'whimsical' ? 'EXCITING' : 'BEDTIME',
        themeTag,
        narrator: narratorVoice,
        characterSummary:
          storyJson.characterSummary || 'A gentle bedtime tale crafted from your family photos.',
        chapters,
        photos: photoUrls,
        photoCount: Math.min(5, Math.max(1, photoUrls.length)),
        approvedDescriptions: descriptions,
        isFavorite: false,
        offlineCached: cachedTtsCount > 0 && cachedTtsCount === chapters.length,
        createdAt: new Date().toISOString(),
        durationMinutes: 4,
      };

      if (currentUser) {
        const docPath = `users/${currentUser.uid}/stories/${newStory.id}`;
        const firestorePayload = toAndroidStoryRecordPayload(
          newStory,
          currentUser.uid,
          descriptions
        );
        // Cache lightweight photo previews locally (Android Firestore rules store photoCount, not photo URLs)
        writeLocalStoryMeta(currentUser.uid, newStory.id, {
          isFavorite: false,
          photos: photoUrls.map((u) => (u.startsWith('data:') && u.length > 150000 ? '' : u)),
        });
        try {
          await setDoc(doc(db, 'users', currentUser.uid, 'stories', newStory.id), firestorePayload);
        } catch (err) {
          handleFirestoreError(err, OperationType.CREATE, docPath);
        }
      } else if (localGuestMode) {
        const updated = [newStory, ...savedStories];
        setSavedStories(updated);
        localStorage.setItem('photo_story_guest_library', JSON.stringify(updated));
      }

      setWritingMilestone(4);
      setWritingPercent(100);
      setActivePlaybackStory(newStory);
      setCurrentChapterIndex(0);
      setAudioCurrentSec(0);

      window.setTimeout(() => {
        setStep(6);
        setActiveTab('bedtime');
      }, 700);
    } catch (err) {
      console.error('Story creation error:', err);
      setWritingError(
        err instanceof Error ? err.message : 'Unable to reach story narration service.'
      );
    }
  };

  // Web Audio Playback + Procedural Cello/Harp Lullaby Engine
  const stopCurrentVoiceover = () => {
    if (progressRafRef.current !== null) {
      cancelAnimationFrame(progressRafRef.current);
      progressRafRef.current = null;
    }
    if (activeSourceRef.current) {
      try {
        activeSourceRef.current.onended = null;
        activeSourceRef.current.stop();
      } catch {
        // Ignore already stopped source
      }
      activeSourceRef.current = null;
    }
  };

  const stopLullabyBed = () => {
    if (lullabyTimerRef.current !== null) {
      window.clearInterval(lullabyTimerRef.current);
      lullabyTimerRef.current = null;
    }
    if (lullabyGainRef.current && audioContextRef.current) {
      try {
        lullabyGainRef.current.gain.setTargetAtTime(0, audioContextRef.current.currentTime, 0.25);
      } catch {
        // ignore
      }
    }
  };

  const startLullabyBed = (ctx: AudioContext) => {
    stopLullabyBed();
    const masterGain = ctx.createGain();
    masterGain.gain.setValueAtTime(0.035, ctx.currentTime);
    masterGain.connect(ctx.destination);
    lullabyGainRef.current = masterGain;

    // Gentle pentatonic harp arpeggio notes (C4, E4, G4, B4, D5)
    const notes = [261.63, 329.63, 392.0, 493.88, 392.0, 329.63];
    let stepIdx = 0;

    const pluckNote = () => {
      if (!lullabyGainRef.current) return;
      const now = ctx.currentTime;
      const osc = ctx.createOscillator();
      const noteGain = ctx.createGain();
      osc.type = 'triangle';
      osc.frequency.setValueAtTime(notes[stepIdx % notes.length], now);
      noteGain.gain.setValueAtTime(0.0001, now);
      noteGain.gain.exponentialRampToValueAtTime(0.35, now + 0.08);
      noteGain.gain.exponentialRampToValueAtTime(0.0001, now + 1.6);
      osc.connect(noteGain);
      noteGain.connect(lullabyGainRef.current);
      osc.start(now);
      osc.stop(now + 1.7);
      stepIdx++;
    };

    pluckNote();
    lullabyTimerRef.current = window.setInterval(pluckNote, 1300);
  };

  const startBufferAtOffset = (
    story: BedtimeStory,
    chapterIdx: number,
    buffer: AudioBuffer,
    offsetSec: number
  ) => {
    const ctx = audioContextRef.current;
    if (!ctx) return;

    stopCurrentVoiceover();
    const safeOffset = Math.max(0, Math.min(offsetSec, Math.max(0, buffer.duration - 0.1)));
    const source = ctx.createBufferSource();
    source.buffer = buffer;
    source.connect(ctx.destination);

    source.onended = () => {
      if (chapterIdx < story.chapters.length - 1) {
        playChapterAudio(story, chapterIdx + 1, 0);
      } else {
        setIsPlaying(false);
        stopLullabyBed();
        setAudioCurrentSec(buffer.duration);
      }
    };

    playbackStartedAtRef.current = ctx.currentTime - safeOffset;
    playbackOffsetRef.current = safeOffset;
    setAudioDurationSec(buffer.duration || 45);
    source.start(0, safeOffset);
    activeSourceRef.current = source;

    const tick = () => {
      if (!audioContextRef.current || !activeSourceRef.current) return;
      const elapsed = audioContextRef.current.currentTime - playbackStartedAtRef.current;
      setAudioCurrentSec(Math.min(buffer.duration, elapsed));
      if (elapsed < buffer.duration) {
        progressRafRef.current = requestAnimationFrame(tick);
      }
    };
    progressRafRef.current = requestAnimationFrame(tick);
  };

  const playChapterAudio = async (
    story: BedtimeStory,
    chapterIdx: number,
    offsetSec = 0
  ) => {
    const requestSeq = ++playRequestSeqRef.current;
    stopCurrentVoiceover();
    setCurrentChapterIndex(chapterIdx);
    setIsPlaying(true);

    if (!audioContextRef.current) {
      const AudioCtx = window.AudioContext || (window as unknown as { webkitAudioContext: typeof AudioContext }).webkitAudioContext;
      audioContextRef.current = new AudioCtx();
    }
    const ctx = audioContextRef.current;
    if (ctx.state === 'suspended') {
      await ctx.resume();
    }
    if (requestSeq !== playRequestSeqRef.current) return;

    if (lullabyEnabled) {
      startLullabyBed(ctx);
    }

    const cachedBuf = await getCachedAudioBuffer(story.id, chapterIdx);
    if (requestSeq !== playRequestSeqRef.current) return;
    if (cachedBuf) {
      try {
        const decoded = await ctx.decodeAudioData(cachedBuf.slice(0));
        if (requestSeq !== playRequestSeqRef.current) return;
        activeBufferRef.current = decoded;
        startBufferAtOffset(story, chapterIdx, decoded, offsetSec);
        return;
      } catch (err) {
        console.error('Audio decode error:', err);
      }
    }

    // If audio was synced from another device or failed earlier, synthesize it on demand
    const chapter = story.chapters[chapterIdx];
    let ttsErrorMsg: string | null = null;
    if (chapter && isOnline) {
      try {
        showToast('Generating chapter voice narration...');
        const ttsRes = await fetch('/api/story/tts', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ text: chapter.narrative, voiceName: story.narrator }),
        });
        if (requestSeq !== playRequestSeqRef.current) return;
        if (ttsRes.ok) {
          const ttsJson = await ttsRes.json();
          if (ttsJson.audioWavBase64) {
            const bin = atob(ttsJson.audioWavBase64);
            const bytes = new Uint8Array(bin.length);
            for (let b = 0; b < bin.length; b++) bytes[b] = bin.charCodeAt(b);
            await cacheAudioBuffer(story.id, chapterIdx, bytes.buffer);
            const decoded = await ctx.decodeAudioData(bytes.buffer.slice(0));
            if (requestSeq !== playRequestSeqRef.current) return;
            activeBufferRef.current = decoded;
            startBufferAtOffset(story, chapterIdx, decoded, offsetSec);
            return;
          }
        } else {
          const errBody = await ttsRes.json().catch(() => ({}));
          ttsErrorMsg = errBody.error || `TTS error ${ttsRes.status}`;
        }
      } catch (err) {
        ttsErrorMsg = err instanceof Error ? err.message : String(err);
      }
    }

    if (requestSeq !== playRequestSeqRef.current) return;
    activeBufferRef.current = null;
    setAudioDurationSec(30);
    setAudioCurrentSec(0);
    showToast(
      ttsErrorMsg
        ? `Voice narration unavailable (${ttsErrorMsg}). Playing lullaby only.`
        : 'Offline: voice narration not cached yet. Playing lullaby.'
    );
  };

  const handleTogglePlay = async () => {
    if (!activePlaybackStory) return;
    if (isPlaying) {
      playRequestSeqRef.current++;
      if (audioContextRef.current) {
        playbackOffsetRef.current = Math.max(
          0,
          audioContextRef.current.currentTime - playbackStartedAtRef.current
        );
      }
      stopCurrentVoiceover();
      stopLullabyBed();
      setIsPlaying(false);
    } else {
      await playChapterAudio(
        activePlaybackStory,
        currentChapterIndex,
        playbackOffsetRef.current
      );
    }
  };

  const handleSeekDelta = (deltaSec: number) => {
    if (!activePlaybackStory) return;
    const nextSec = Math.max(0, Math.min(audioDurationSec, audioCurrentSec + deltaSec));
    playbackOffsetRef.current = nextSec;
    setAudioCurrentSec(nextSec);
    if (isPlaying && activeBufferRef.current) {
      startBufferAtOffset(
        activePlaybackStory,
        currentChapterIndex,
        activeBufferRef.current,
        nextSec
      );
    }
  };

  const handleSeekPercent = (pct: number) => {
    if (!activePlaybackStory) return;
    const nextSec = (pct / 100) * audioDurationSec;
    playbackOffsetRef.current = nextSec;
    setAudioCurrentSec(nextSec);
    if (isPlaying && activeBufferRef.current) {
      startBufferAtOffset(
        activePlaybackStory,
        currentChapterIndex,
        activeBufferRef.current,
        nextSec
      );
    }
  };

  const handleToggleLullaby = () => {
    const next = !lullabyEnabled;
    setLullabyEnabled(next);
    if (!isPlaying || !audioContextRef.current) return;
    if (next) {
      startLullabyBed(audioContextRef.current);
    } else {
      stopLullabyBed();
    }
  };

  const handleSelectSleepTimer = (mins: number | null) => {
    if (sleepTimerIntervalRef.current !== null) {
      window.clearInterval(sleepTimerIntervalRef.current);
      sleepTimerIntervalRef.current = null;
    }
    setSleepTimerMinutes(mins);
    if (mins === null) {
      setSleepTimerRemainingSec(null);
      return;
    }

    setSleepTimerRemainingSec(mins * 60);
    sleepTimerIntervalRef.current = window.setInterval(() => {
      setSleepTimerRemainingSec((prev) => {
        if (prev === null || prev <= 1) {
          if (sleepTimerIntervalRef.current !== null) {
            window.clearInterval(sleepTimerIntervalRef.current);
          }
          stopCurrentVoiceover();
          stopLullabyBed();
          setIsPlaying(false);
          setSleepTimerMinutes(null);
          return null;
        }
        return prev - 1;
      });
    }, 1000);
  };

  const handleToggleFavorite = async (story: BedtimeStory) => {
    const nextFav = !story.isFavorite;
    if (activePlaybackStory?.id === story.id) {
      setActivePlaybackStory({ ...story, isFavorite: nextFav });
    }
    const updated = savedStories.map((s) =>
      s.id === story.id ? { ...s, isFavorite: nextFav } : s
    );
    setSavedStories(updated);

    if (currentUser) {
      writeLocalStoryMeta(currentUser.uid, story.id, { isFavorite: nextFav });
    } else if (localGuestMode) {
      localStorage.setItem('photo_story_guest_library', JSON.stringify(updated));
    }
    showToast(nextFav ? 'Added to Bedtime Favorites.' : 'Removed from Favorites.');
  };

  const confirmDeleteStory = async () => {
    if (!storyPendingDelete) return;
    const target = storyPendingDelete;
    setStoryPendingDelete(null);

    if (activePlaybackStory?.id === target.id) {
      stopCurrentVoiceover();
      stopLullabyBed();
      setIsPlaying(false);
      setActivePlaybackStory(null);
    }

    if (currentUser) {
      const docPath = `users/${currentUser.uid}/stories/${target.id}`;
      try {
        await deleteDoc(doc(db, 'users', currentUser.uid, 'stories', target.id));
      } catch (err) {
        handleFirestoreError(err, OperationType.DELETE, docPath);
      }
    } else if (localGuestMode) {
      const updated = savedStories.filter((s) => s.id !== target.id);
      setSavedStories(updated);
      localStorage.setItem('photo_story_guest_library', JSON.stringify(updated));
    }
    showToast('Story removed from your library.');
  };

  const progressPercent = audioDurationSec > 0 ? (audioCurrentSec / audioDurationSec) * 100 : 0;

  return (
    <div className="min-h-full flex flex-col bg-[#FDFBF7] text-[#1f1b17] font-sans">
      {/* Offline Banner */}
      {!isOnline && (
        <div className="bg-[#1E1B4B] text-[#ffdcc3] px-4 py-2 text-xs font-semibold text-center flex items-center justify-center gap-2">
          <AlertCircle className="w-4 h-4 text-[#F59E0B] shrink-0" />
          <span>Offline Mode · Playing locally cached bedtime stories</span>
        </div>
      )}

      {/* Clean 3-Zone Top Navigation Bar */}
      <header className="sticky top-0 z-40 bg-[#FDFBF7]/90 backdrop-blur-md border-b border-[#F3E8D6]">
        <div className="max-w-5xl mx-auto px-5 py-3 flex items-center justify-between gap-8">
          {/* Zone 1: Brand Wordmark */}
          <button
            type="button"
            onClick={() => {
              setActiveTab('stories');
              setStep(1);
            }}
            className="flex items-center gap-2.5 whitespace-nowrap shrink-0 cursor-pointer text-left"
          >
            <img
              src="/assets/aistudio/photo_story_icon_1795686044460_3a6d0943.jpg"
              alt="Aesop"
              className="w-9 h-9 rounded-xl object-cover shadow-sm border border-[#F3E8D6]"
            />
            <span className="font-display font-bold text-lg tracking-tight text-[#1f1b17]">
              Aesop
            </span>
          </button>

          {/* Zone 2: Clean Desktop Navigation Links */}
          <nav className="hidden md:flex items-center gap-7 text-sm font-semibold text-[#554336]">
            <button
              type="button"
              onClick={() => {
                setActiveTab('stories');
                setStep(1);
              }}
              className={`whitespace-nowrap shrink-0 py-1 transition-colors cursor-pointer ${
                activeTab === 'stories'
                  ? 'text-[#D97706] underline underline-offset-8 decoration-2'
                  : 'hover:text-[#1f1b17]'
              }`}
            >
              Stories
            </button>
            <button
              type="button"
              onClick={() => {
                setActiveTab('create');
                if (step < 2 || step === 6) setStep(2);
              }}
              className={`whitespace-nowrap shrink-0 py-1 transition-colors cursor-pointer ${
                activeTab === 'create'
                  ? 'text-[#D97706] underline underline-offset-8 decoration-2'
                  : 'hover:text-[#1f1b17]'
              }`}
            >
              Create Story
            </button>
            <button
              type="button"
              onClick={() => {
                setActiveTab('bedtime');
                if (activePlaybackStory) setStep(6);
              }}
              className={`whitespace-nowrap shrink-0 py-1 transition-colors cursor-pointer ${
                activeTab === 'bedtime'
                  ? 'text-[#D97706] underline underline-offset-8 decoration-2'
                  : 'hover:text-[#1f1b17]'
              }`}
            >
              Dream Room
            </button>
          </nav>

          {/* Zone 3: Install PWA + Auth Control */}
          <div className="flex items-center gap-2.5 shrink-0">
            <PWAInstallButton />

            {authLoading ? (
              <div className="w-20 h-9 rounded-full bg-[#f0e6e0] animate-pulse" />
            ) : currentUser && !currentUser.isAnonymous ? (
              <div className="flex items-center gap-2 bg-[#f6ece6] border border-[#F3E8D6] pl-2 pr-1.5 py-1 rounded-full">
                {currentUser.photoURL ? (
                  <img
                    src={currentUser.photoURL}
                    alt={currentUser.displayName || 'Parent'}
                    referrerPolicy="no-referrer"
                    className="w-7 h-7 rounded-full object-cover border border-[#F3E8D6]"
                  />
                ) : (
                  <span className="w-7 h-7 rounded-full bg-[#1E1B4B] text-[#ffdcc3] text-xs font-bold flex items-center justify-center">
                    {(currentUser.displayName || currentUser.email || 'P')[0].toUpperCase()}
                  </span>
                )}
                <span className="text-xs font-semibold text-[#1f1b17] max-w-[96px] truncate whitespace-nowrap">
                  {currentUser.displayName?.split(' ')[0] || 'Google'}
                </span>
                <button
                  type="button"
                  onClick={handleSignOut}
                  aria-label="Sign out"
                  className="w-8 h-8 rounded-full bg-white text-[#554336] hover:text-[#ba1a1a] flex items-center justify-center transition cursor-pointer"
                >
                  <LogOut className="w-3.5 h-3.5" />
                </button>
              </div>
            ) : currentUser || localGuestMode ? (
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={handleGoogleSignIn}
                  className="btn-secondary-outline rounded-full px-3.5 min-h-[38px] text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer"
                >
                  Sign in with Google
                </button>
                <button
                  type="button"
                  onClick={handleSignOut}
                  aria-label="Exit Guest session"
                  title="Guest session · Sign out"
                  className="w-9 h-9 rounded-full bg-[#f6ece6] border border-[#F3E8D6] text-[#554336] hover:text-[#ba1a1a] flex items-center justify-center transition cursor-pointer"
                >
                  <LogOut className="w-3.5 h-3.5" />
                </button>
              </div>
            ) : (
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={handleGuestSignIn}
                  className="px-3 py-2 text-xs font-semibold text-[#78716C] hover:text-[#D97706] whitespace-nowrap shrink-0 cursor-pointer"
                >
                  Guest
                </button>
                <button
                  type="button"
                  onClick={handleGoogleSignIn}
                  className="btn-secondary-outline rounded-full px-4 min-h-[40px] text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer"
                >
                  Sign in with Google
                </button>
              </div>
            )}
          </div>
        </div>
      </header>

      {/* DESIGN.md Floating Step Routing Pill (Shown during Steps 2–6) */}
      {(activeTab === 'create' || (activeTab === 'bedtime' && activePlaybackStory)) && (
        <StepRoutingPill
          currentStep={activeTab === 'bedtime' ? 6 : step}
          onStepClick={(targetStep) => {
            if (targetStep === 1) {
              setActiveTab('stories');
              setStep(1);
            } else if (targetStep === 6 && activePlaybackStory) {
              setActiveTab('bedtime');
              setStep(6);
            } else {
              setActiveTab('create');
              setStep(targetStep);
            }
          }}
        />
      )}

      {/* Main Content Container (20px mobile padding, expands cleanly on desktop) */}
      <main className="flex-1 max-w-5xl w-full mx-auto px-5 py-6 pb-32">
        {/* ================= STEP 1: HOME & LIBRARY ================= */}
        {activeTab === 'stories' && (
          <div className="space-y-8 animate-soft-reveal">
            {/* Hero Evening Greeting Card + Quick Stats Split */}
            <div className="grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
              <section className="lg:col-span-8 relative overflow-hidden rounded-3xl bg-[#1E1B4B] text-[#FDFBF7] p-6 sm:p-8 shadow-[0_12px_32px_rgba(30,27,75,0.16)] flex flex-col justify-between">
                <div className="space-y-3 max-w-xl">
                  <p className="text-xs font-semibold text-[#ffdcc3] tracking-wide">
                    Evening Storytime · On-Device Privacy
                  </p>
                  <h1 className="font-display text-[32px] leading-[40px] sm:text-[40px] sm:leading-[48px] font-bold tracking-tight">
                    Good evening,{' '}
                    {currentUser && !currentUser.isAnonymous
                      ? currentUser.displayName?.split(' ')[0] || 'Sarah'
                      : 'Sarah'}
                  </h1>
                  <p className="text-sm sm:text-base text-[#e3dfff] leading-relaxed">
                    Pick up to 5 everyday family photos to weave a calm, custom bedtime tale with
                    gentle Gemini narration and soft cello &amp; harp lullabies.
                  </p>
                </div>

                <div className="pt-6 flex flex-wrap items-center gap-3">
                  <button
                    type="button"
                    onClick={() => {
                      setActiveTab('create');
                      setStep(2);
                    }}
                    className="btn-primary-cushion rounded-full px-6 min-h-[48px] text-sm font-semibold inline-flex items-center gap-2 cursor-pointer"
                  >
                    <Camera className="w-4 h-4" />
                    <span>Make a Story</span>
                    <ArrowRight className="w-4 h-4" />
                  </button>

                  {(!currentUser || currentUser.isAnonymous || localGuestMode) && (
                    <button
                      type="button"
                      onClick={handleGoogleSignIn}
                      className="rounded-full px-5 min-h-[48px] text-sm font-semibold border border-white/25 text-[#FDFBF7] hover:bg-white/10 transition cursor-pointer"
                    >
                      Sign in with Google to Sync
                    </button>
                  )}
                </div>
              </section>

              {/* Quick Stats Card Stack */}
              <aside className="lg:col-span-4 grid grid-cols-2 lg:grid-cols-1 gap-4">
                <div className="elevation-1 rounded-3xl p-5 flex flex-col justify-between">
                  <span className="text-xs font-semibold text-[#78716C]">Stories Created</span>
                  <div className="flex items-baseline justify-between pt-2">
                    <span className="font-display text-3xl font-bold text-[#1f1b17] tabular-nums">
                      {savedStories.length}
                    </span>
                    <span className="text-xs font-semibold text-[#8d4b00]">Saved Tales</span>
                  </div>
                </div>

                <div className="elevation-1 rounded-3xl p-5 flex flex-col justify-between">
                  <span className="text-xs font-semibold text-[#78716C]">Photos Treasured</span>
                  <div className="flex items-baseline justify-between pt-2">
                    <span className="font-display text-3xl font-bold text-[#1f1b17] tabular-nums">
                      {savedStories.reduce((acc, s) => acc + (s.photoCount || s.photos?.length || 3), 0)}
                    </span>
                    <span className="inline-flex items-center gap-1 text-xs font-semibold text-[#1E1B4B]">
                      <Shield className="w-3.5 h-3.5 text-[#D97706]" />
                      Local Only
                    </span>
                  </div>
                </div>
              </aside>
            </div>

            {/* Inline Firebase Auth or Firestore Sync Notice */}
            {(authError || syncError) && (
              <div className="rounded-2xl bg-[#ffdad6]/50 border border-[#ba1a1a]/25 p-4 flex items-start gap-3 text-sm text-[#93000a]">
                <AlertCircle className="w-5 h-5 shrink-0 mt-0.5" />
                <div className="space-y-2 flex-1">
                  <p className="font-semibold">Firebase Sync Setup Needed</p>
                  <p className="text-xs leading-relaxed">{authError || syncError}</p>
                  {authError && authError.toLowerCase().includes('popup') && (
                    <div className="pt-1 flex flex-wrap gap-2">
                      <a
                        href={window.location.href}
                        target="_blank"
                        rel="noopener noreferrer"
                        className="inline-flex items-center gap-1.5 rounded-full bg-[#1E1B4B] text-[#FDFBF7] px-4 py-1.5 text-xs font-semibold hover:opacity-90 transition"
                      >
                        <span>Open App in New Tab</span>
                        <ArrowRight className="w-3.5 h-3.5" />
                      </a>
                    </div>
                  )}
                </div>
                <button
                  type="button"
                  onClick={() => {
                    setAuthError(null);
                    setSyncError(null);
                  }}
                  aria-label="Dismiss notice"
                  className="text-[#93000a] hover:opacity-75 cursor-pointer"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
            )}

            {/* Saved Bedtime Stories Library */}
            <section className="space-y-4">
              <div className="flex flex-wrap items-baseline justify-between gap-2">
                <h2 className="font-display text-[22px] leading-[28px] font-semibold text-[#1f1b17]">
                  Saved Bedtime Stories
                </h2>
                <div className="flex items-center gap-3 text-xs font-semibold text-[#78716C] tabular-nums">
                  <span>
                    {currentUser && !currentUser.isAnonymous
                      ? `Google Sync · ${currentUser.email || 'Connected'}`
                      : currentUser?.isAnonymous || localGuestMode
                      ? 'Guest Mode (Device Only)'
                      : 'Sign in to view synced stories'}
                  </span>
                  <span aria-hidden="true">·</span>
                  <span>{savedStories.length} in library</span>
                </div>
              </div>

              {loadingStories ? (
                <div className="elevation-1 rounded-3xl p-10 text-center text-sm text-[#78716C]">
                  Loading your bedtime library...
                </div>
              ) : savedStories.length === 0 ? (
                <div className="elevation-1 rounded-3xl p-8 sm:p-12 text-center space-y-4">
                  <div className="w-16 h-16 rounded-full bg-[#fcf2eb] border border-[#F3E8D6] mx-auto flex items-center justify-center text-[#D97706]">
                    <BookOpen className="w-7 h-7" />
                  </div>
                  <div className="space-y-1.5 max-w-md mx-auto">
                    <h3 className="font-display text-lg font-semibold text-[#1f1b17]">
                      Your Bedtime Shelf Is Ready
                    </h3>
                    <p className="text-sm text-[#554336] leading-relaxed">
                      Choose up to 5 photos from today to craft your first soothing audio story, or
                      sign in with Google to view stories synced from your Android app.
                    </p>
                  </div>
                  <div className="pt-2 flex flex-wrap justify-center gap-3">
                    {(!currentUser || currentUser.isAnonymous || localGuestMode) && (
                      <button
                        type="button"
                        onClick={handleGoogleSignIn}
                        className="btn-secondary-outline rounded-full px-6 min-h-[48px] text-sm font-semibold cursor-pointer"
                      >
                        Sign in with Google
                      </button>
                    )}
                    <button
                      type="button"
                      onClick={() => {
                        setActiveTab('create');
                        setStep(2);
                      }}
                      className="btn-primary-cushion rounded-full px-6 min-h-[48px] text-sm font-semibold cursor-pointer"
                    >
                      Make First Story
                    </button>
                  </div>
                </div>
              ) : (
                <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
                  {savedStories.map((story) => {
                    const thumb = story.photos?.find((p) => !!p);
                    return (
                      <article
                        key={story.id}
                        onClick={() => {
                          setActivePlaybackStory(story);
                          setCurrentChapterIndex(0);
                          setAudioCurrentSec(0);
                          setActiveTab('bedtime');
                        }}
                        className="elevation-1 rounded-3xl p-4 sm:p-5 hover:border-[#D97706] transition-all cursor-pointer flex gap-4 items-center group"
                      >
                        <div className="photo-print-frame w-24 h-24 shrink-0 overflow-hidden">
                          <div className="w-full h-full rounded-[20px] overflow-hidden bg-[#fcf2eb] flex items-center justify-center">
                            {thumb ? (
                              <img
                                src={thumb}
                                alt={story.title}
                                referrerPolicy="no-referrer"
                                className="w-full h-full object-cover"
                              />
                            ) : (
                              <Moon className="w-7 h-7 text-[#D97706]" />
                            )}
                          </div>
                        </div>

                        <div className="flex-1 min-w-0 space-y-1.5">
                          <div className="flex items-start justify-between gap-2">
                            <h3 className="font-display text-base sm:text-lg font-semibold text-[#1f1b17] group-hover:text-[#D97706] transition-colors truncate">
                              {story.title}
                            </h3>
                            <div className="flex items-center gap-1 shrink-0">
                              <button
                                type="button"
                                aria-label="Toggle favorite"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  handleToggleFavorite(story);
                                }}
                                className={`w-9 h-9 rounded-full flex items-center justify-center transition cursor-pointer ${
                                  story.isFavorite
                                    ? 'text-[#BE185D] bg-[#ffd9e0]/60'
                                    : 'text-[#78716C] hover:text-[#BE185D]'
                                }`}
                              >
                                <Heart className={`w-4 h-4 ${story.isFavorite ? 'fill-current' : ''}`} />
                              </button>
                              <button
                                type="button"
                                aria-label="Delete story"
                                onClick={(e) => {
                                  e.stopPropagation();
                                  setStoryPendingDelete(story);
                                }}
                                className="w-9 h-9 rounded-full flex items-center justify-center text-[#78716C] hover:text-[#ba1a1a] transition cursor-pointer"
                              >
                                <X className="w-4 h-4" />
                              </button>
                            </div>
                          </div>

                          <p className="text-xs sm:text-sm text-[#554336] line-clamp-2">
                            {story.characterSummary}
                          </p>

                          {/* Clean unboxed typographic metadata */}
                          <div className="flex flex-wrap items-center gap-1.5 text-xs font-medium text-[#78716C] pt-1 tabular-nums">
                            <span>{story.durationMinutes || 4} min</span>
                            <span aria-hidden="true">·</span>
                            <span>{story.narrator} Voice</span>
                            <span aria-hidden="true">·</span>
                            <span className="capitalize">{story.tone}</span>
                            <span aria-hidden="true">·</span>
                            <span className="text-[#8d4b00] font-semibold">
                              {story.chapters?.length || 3} Chapters
                            </span>
                          </div>
                        </div>
                      </article>
                    );
                  })}
                </div>
              )}
            </section>
          </div>
        )}

        {/* ================= STEP 2: PICK PHOTOS ================= */}
        {activeTab === 'create' && step === 2 && (
          <div className="space-y-6 animate-soft-reveal">
            <div className="elevation-1 rounded-3xl p-5 sm:p-8 space-y-6">
              <div className="flex flex-col sm:flex-row sm:items-end justify-between gap-4">
                <div className="space-y-1">
                  <h2 className="font-display text-[26px] leading-[34px] font-semibold text-[#1f1b17]">
                    Pick Up to 5 Photos for Tonight&apos;s Arc
                  </h2>
                  <p className="text-sm text-[#554336]">
                    Tap 1 to 5 photos from your camera roll or starter memories to shape your
                    bedtime chapters.
                  </p>
                </div>

                <label className="btn-secondary-outline rounded-full px-5 min-h-[48px] text-sm font-semibold inline-flex items-center justify-center gap-2 cursor-pointer shrink-0">
                  <Camera className="w-4 h-4" />
                  <span>Choose Photos</span>
                  <input
                    type="file"
                    accept="image/*"
                    multiple
                    onChange={handlePhotoUpload}
                    className="hidden"
                  />
                </label>
              </div>

              {/* Story Sequence Tray (Up to 5 Keepsake Slots) */}
              <div className="rounded-3xl bg-[#f6ece6] border border-[#F3E8D6] p-4 space-y-3">
                <div className="flex items-center justify-between text-xs font-semibold text-[#554336]">
                  <span>Story Sequence</span>
                  <span className="tabular-nums">{selectedPhotos.length} of {MAX_PHOTOS} selected</span>
                </div>

                <div className="grid grid-cols-2 sm:grid-cols-5 gap-3 sm:gap-4">
                  {[0, 1, 2, 3, 4].map((slotIdx) => {
                    const photo = selectedPhotos[slotIdx];
                    return (
                      <div key={slotIdx} className="photo-print-frame">
                        <div className="relative aspect-[4/3] w-full rounded-[20px] overflow-hidden bg-[#fcf2eb] flex flex-col items-center justify-center">
                          {photo ? (
                            <>
                              <img
                                src={photo.url}
                                alt={photo.label}
                                referrerPolicy="no-referrer"
                                className="w-full h-full object-cover"
                              />
                              <div className="absolute inset-0 bg-gradient-to-t from-[#1E1B4B]/70 via-transparent to-transparent" />
                              <button
                                type="button"
                                aria-label={`Remove slot ${slotIdx + 1}`}
                                onClick={() => removePhotoSlot(slotIdx)}
                                className="absolute top-1.5 right-1.5 w-8 h-8 rounded-full bg-[#1E1B4B]/80 text-white flex items-center justify-center hover:bg-[#1E1B4B] transition cursor-pointer"
                              >
                                <X className="w-4 h-4" />
                              </button>
                              <span className="absolute bottom-2 left-2 px-2.5 py-0.5 rounded-full bg-[#D97706] text-white text-[11px] font-bold">
                                {slotIdx + 1} · {ROLE_ORDER[slotIdx]}
                              </span>
                            </>
                          ) : (
                            <div className="text-center p-2 space-y-1">
                              <span className="w-7 h-7 rounded-full bg-[#eae1da] text-[#554336] text-xs font-bold inline-flex items-center justify-center tabular-nums">
                                {slotIdx + 1}
                              </span>
                              <p className="text-[11px] font-semibold text-[#78716C]">
                                {ROLE_ORDER[slotIdx]}
                              </p>
                            </div>
                          )}
                        </div>
                      </div>
                    );
                  })}
                </div>
              </div>

              {/* Camera Roll 2-Column (4-col on Desktop) Keepsake Grid */}
              <div className="space-y-3">
                <p className="text-xs font-semibold text-[#78716C]">Today&apos;s Camera Roll</p>
                <div className="grid grid-cols-2 md:grid-cols-4 gap-4">
                  {cameraRollItems.map((photo) => {
                    const selectedIdx = selectedPhotos.findIndex((p) => p.id === photo.id);
                    const isSelected = selectedIdx !== -1;
                    const ordinalLabel = ['1st', '2nd', '3rd', '4th', '5th'][selectedIdx] || `${selectedIdx + 1}`;

                    return (
                      <button
                        key={photo.id}
                        type="button"
                        onClick={() => togglePhotoSelection(photo)}
                        className={`photo-print-frame group text-left transition-all cursor-pointer ${
                          isSelected
                            ? 'ring-2 ring-[#D97706] shadow-[0_8px_20px_rgba(217,119,6,0.16)]'
                            : 'hover:border-[#D97706]/60'
                        }`}
                      >
                        <div className="relative aspect-[4/3] w-full rounded-[20px] overflow-hidden bg-[#f6ece6]">
                          <img
                            src={photo.url}
                            alt={photo.label}
                            referrerPolicy="no-referrer"
                            className="w-full h-full object-cover group-hover:scale-105 transition-transform duration-300"
                          />
                          <div className="absolute inset-0 bg-gradient-to-t from-[#1E1B4B]/80 via-transparent to-transparent" />

                          {/* Top-Right Status Badge (DESIGN.md Rose Mulberry / Honey Amber) */}
                          <span
                            className={`absolute top-2 right-2 px-2.5 py-0.5 rounded-full text-[10px] font-bold text-white ${
                              isSelected ? 'bg-[#D97706]' : 'bg-[#BE185D]'
                            }`}
                          >
                            {isSelected ? ordinalLabel : photo.detectionTag || 'Ready'}
                          </span>

                          <div className="absolute bottom-2.5 left-3 right-3">
                            <p className="text-xs font-semibold text-white truncate">
                              {photo.label}
                            </p>
                            <p className="text-[11px] text-[#ffdcc3] tabular-nums">
                              {photo.timestamp}
                            </p>
                          </div>
                        </div>
                      </button>
                    );
                  })}
                </div>
              </div>

              {/* Privacy Note & Primary CTA */}
              <div className="pt-4 border-t border-[#F3E8D6] flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                <p className="text-xs text-[#554336] flex items-center gap-2">
                  <Shield className="w-4 h-4 text-[#8d4b00] shrink-0" />
                  <span>Photos are analyzed strictly on-device. Raw images are never uploaded.</span>
                </p>

                <button
                  type="button"
                  disabled={selectedPhotos.length === 0 || selectedPhotos.length > MAX_PHOTOS}
                  onClick={startPhotoAnalysis}
                  className={`rounded-full px-7 min-h-[48px] text-sm font-semibold inline-flex items-center justify-center gap-2 shrink-0 ${
                    selectedPhotos.length > 0 && selectedPhotos.length <= MAX_PHOTOS
                      ? 'btn-primary-cushion cursor-pointer'
                      : 'bg-[#eae1da] text-[#78716C] cursor-not-allowed'
                  }`}
                >
                  <span>
                    {selectedPhotos.length === 0
                      ? 'Pick 1–5 Photos'
                      : `Analyze ${selectedPhotos.length} ${selectedPhotos.length === 1 ? 'Photo' : 'Photos'}`}
                  </span>
                  <ArrowRight className="w-4 h-4" />
                </button>
              </div>
            </div>
          </div>
        )}

        {/* ================= STEP 3: ANALYZING PHOTOS (STRICT ON-DEVICE VISION) ================= */}
        {activeTab === 'create' && step === 3 && (
          <div className="space-y-6 animate-soft-reveal">
            <div className="elevation-1 rounded-3xl p-6 sm:p-8 space-y-6">
              {capabilityReport && !capabilityReport.supported ? (
                /* Strict Device Not Supported End State */
                <div className="py-4 space-y-6 text-center max-w-lg mx-auto">
                  <div className="w-16 h-16 rounded-full bg-[#ffdad6] text-[#ba1a1a] mx-auto flex items-center justify-center">
                    <AlertCircle className="w-8 h-8" />
                  </div>
                  <div className="space-y-2">
                    <h2 className="font-display text-2xl font-semibold text-[#1f1b17]">
                      Device Not Supported
                    </h2>
                    <p className="text-sm sm:text-base text-[#554336] leading-relaxed">
                      Aesop keeps your family photos 100% private by running vision analysis
                      locally with Chrome&apos;s Built-in AI (Gemini Nano). This browser or device
                      does not currently support on-device multimodal image input.
                    </p>
                  </div>

                  <div className="rounded-2xl bg-[#fcf2eb] border border-[#F3E8D6] p-4 text-left space-y-2 text-xs text-[#554336]">
                    <p className="font-semibold text-[#1f1b17]">Diagnostic Summary</p>
                    <p>{capabilityReport.reason}</p>
                    <p className="pt-1 text-[#78716C]">
                      To test on desktop Chrome: enable{' '}
                      <code className="text-[#8d4b00]">
                        chrome://flags/#prompt-api-for-gemini-nano-multimodal-input
                      </code>{' '}
                      and{' '}
                      <code className="text-[#8d4b00]">
                        chrome://flags/#optimization-guide-on-device-model
                      </code>
                      , then relaunch Chrome.
                    </p>
                  </div>

                  <div className="flex flex-wrap justify-center gap-3">
                    <button
                      type="button"
                      onClick={() => {
                        setActiveTab('stories');
                        setStep(1);
                      }}
                      className="btn-primary-cushion rounded-full px-6 min-h-[48px] text-sm font-semibold cursor-pointer"
                    >
                      Return to Story Library
                    </button>
                    <button
                      type="button"
                      onClick={startPhotoAnalysis}
                      className="btn-secondary-outline rounded-full px-6 min-h-[48px] text-sm font-semibold cursor-pointer"
                    >
                      Re-check Device
                    </button>
                  </div>
                </div>
              ) : needsUserDownloadGesture ? (
                /* Downloadable Gemini Nano Model Prompt */
                <div className="py-6 space-y-5 text-center max-w-md mx-auto">
                  <div className="w-16 h-16 rounded-full bg-[#ffdcc3] text-[#8d4b00] mx-auto flex items-center justify-center">
                    <Sparkles className="w-8 h-8" />
                  </div>
                  <div className="space-y-2">
                    <h2 className="font-display text-2xl font-semibold text-[#1f1b17]">
                      Download Local Vision Model
                    </h2>
                    <p className="text-sm text-[#554336]">
                      Chrome Built-in AI (Gemini Nano) is supported on this device and ready to
                      download locally so your photos never leave your device.
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={runSequentialOnDeviceExtraction}
                    className="btn-primary-cushion rounded-full px-7 min-h-[48px] text-sm font-semibold cursor-pointer"
                  >
                    Download &amp; Analyze Photos
                  </button>
                </div>
              ) : (
                /* Active Sequential Analysis UI */
                <div className="space-y-6">
                  <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                    <div>
                      <h2 className="font-display text-2xl font-semibold text-[#1f1b17]">
                        Analyzing Photos On-Device
                      </h2>
                      <p className="text-sm text-[#554336]">
                        {modelDownloadPct !== null && modelDownloadPct < 100
                          ? `Downloading Gemini Nano locally (${modelDownloadPct}%)`
                          : isPaused
                          ? 'Processing paused by parent'
                          : 'Describing one memory at a time inside Chrome'}
                      </p>
                    </div>
                    <span className="font-display text-2xl font-bold text-[#D97706] tabular-nums">
                      {analysisProgressPct}%
                    </span>
                  </div>

                  {/* Overall Progress Track */}
                  <div className="w-full h-2.5 rounded-full bg-[#f0e6e0] overflow-hidden">
                    <div
                      className="h-full rounded-full bg-gradient-to-r from-[#F59E0B] to-[#D97706] transition-all duration-300"
                      style={{ width: `${analysisProgressPct}%` }}
                    />
                  </div>

                  {/* Per-Photo Status Cards */}
                  <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
                    {selectedPhotos.map((photo, idx) => {
                      const state = analysisStates[idx];
                      return (
                        <div
                          key={photo.id}
                          className="rounded-2xl bg-[#fcf2eb] border border-[#F3E8D6] p-4 space-y-3"
                        >
                          <div className="flex items-center gap-3">
                            <img
                              src={photo.url}
                              alt={photo.label}
                              referrerPolicy="no-referrer"
                              className="w-12 h-12 rounded-xl object-cover shrink-0 border border-[#F3E8D6]"
                            />
                            <div className="min-w-0 flex-1">
                              <p className="text-xs font-bold text-[#1E1B4B]">
                                Photo {idx + 1} · {ROLE_ORDER[idx]}
                              </p>
                              <p className="text-xs text-[#78716C] capitalize">
                                {state?.status || 'queued'}
                              </p>
                            </div>
                            {state?.status === 'completed' && (
                              <span className="w-7 h-7 rounded-full bg-[#1E1B4B] text-[#F59E0B] flex items-center justify-center shrink-0">
                                <Check className="w-4 h-4" />
                              </span>
                            )}
                          </div>

                          {state?.status === 'completed' && (
                            <p className="text-xs text-[#554336] line-clamp-3 leading-relaxed">
                              {state.description}
                            </p>
                          )}
                          {state?.keywords && state.keywords.length > 0 && (
                            <div className="flex flex-wrap gap-1.5">
                              {state.keywords.map((kw, kIdx) => (
                                <span
                                  key={kIdx}
                                  className="px-2.5 py-0.5 rounded-full bg-white border border-[#F3E8D6] text-[11px] font-medium text-[#554336]"
                                >
                                  {kw}
                                </span>
                              ))}
                            </div>
                          )}
                        </div>
                      );
                    })}
                  </div>

                  {/* Bedtime Privacy Promise + Pause Control */}
                  <div className="rounded-2xl bg-[#f6ece6] border border-[#F3E8D6] p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-4">
                    <div className="flex items-center gap-3 text-xs text-[#554336]">
                      <Shield className="w-5 h-5 text-[#8d4b00] shrink-0" />
                      <span>
                        <strong className="text-[#1f1b17]">Bedtime Privacy Promise:</strong>{' '}
                        Original photos never leave this device.
                      </span>
                    </div>

                    {analyzing && (
                      <button
                        type="button"
                        onClick={togglePauseAnalysis}
                        className="btn-secondary-outline rounded-full px-5 min-h-[44px] text-xs font-semibold inline-flex items-center justify-center gap-1.5 cursor-pointer shrink-0"
                      >
                        {isPaused ? <Play className="w-3.5 h-3.5" /> : <Pause className="w-3.5 h-3.5" />}
                        <span>{isPaused ? 'Resume Processing' : 'Pause Processing'}</span>
                      </button>
                    )}
                  </div>
                </div>
              )}
            </div>
          </div>
        )}

        {/* ================= STEP 4: REVIEW & EDIT DETAILS ================= */}
        {activeTab === 'create' && step === 4 && (
          <div className="space-y-6 animate-soft-reveal">
            <div className="elevation-1 rounded-3xl p-5 sm:p-8 space-y-6">
              <div className="space-y-1">
                <h2 className="font-display text-[26px] leading-[34px] font-semibold text-[#1f1b17]">
                  Review &amp; Personalize Story Details
                </h2>
                <p className="text-sm text-[#554336]">
                  Tweak your on-device descriptions, pick a sleepy theme, and choose a narrator
                  voice before crafting the tale.
                </p>
              </div>

              {/* 3 Editable Story Element Cards with Keepsake Photo Frames */}
              <div className="grid grid-cols-1 md:grid-cols-3 gap-5">
                {selectedPhotos.map((photo, idx) => {
                  const state = analysisStates[idx];
                  return (
                    <div
                      key={photo.id}
                      className="rounded-3xl bg-[#fcf2eb] border border-[#F3E8D6] p-4 space-y-3"
                    >
                      <div className="photo-print-frame">
                        <div className="relative aspect-[4/3] rounded-[20px] overflow-hidden">
                          <img
                            src={photo.url}
                            alt={photo.label}
                            referrerPolicy="no-referrer"
                            className="w-full h-full object-cover"
                          />
                          <span className="absolute top-2 right-2 px-2.5 py-0.5 rounded-full bg-[#BE185D] text-white text-[10px] font-bold">
                            {ROLE_ORDER[idx]}
                          </span>
                        </div>
                      </div>

                      <label className="block space-y-1.5">
                        <span className="text-xs font-semibold text-[#554336]">
                          Chapter {idx + 1} Description
                        </span>
                        <textarea
                          value={state?.description || ''}
                          onChange={(e) => {
                            const updated = [...analysisStates];
                            updated[idx] = { ...updated[idx], description: e.target.value };
                            setAnalysisStates(updated);
                          }}
                          className="input-warm w-full p-3 text-sm text-[#1f1b17] h-24 resize-none leading-relaxed"
                        />
                      </label>
                    </div>
                  );
                })}
              </div>

              {/* Story Tone & Theme Chips (DESIGN.md Chips Styling) */}
              <div className="grid grid-cols-1 md:grid-cols-2 gap-6 pt-4 border-t border-[#F3E8D6]">
                <div className="space-y-3">
                  <div className="flex items-center justify-between">
                    <span className="text-xs font-bold text-[#1f1b17]">Story Tone</span>
                    <span className="text-xs font-medium text-[#8d4b00]">Tuned for Nighttime</span>
                  </div>
                  <div className="flex flex-wrap gap-2.5">
                    <button
                      type="button"
                      onClick={() => setStoryTone('calming')}
                      className={`min-h-[44px] px-4 rounded-full text-xs font-semibold inline-flex items-center gap-2 transition cursor-pointer ${
                        storyTone === 'calming'
                          ? 'bg-[#1E1B4B] text-[#FDFBF7]'
                          : 'bg-[#F5F5F4] text-[#78716C] hover:text-[#1f1b17]'
                      }`}
                    >
                      <Moon className={`w-3.5 h-3.5 ${storyTone === 'calming' ? 'text-[#F59E0B]' : ''}`} />
                      <span>Calming &amp; Sleepy</span>
                    </button>

                    <button
                      type="button"
                      onClick={() => setStoryTone('whimsical')}
                      className={`min-h-[44px] px-4 rounded-full text-xs font-semibold inline-flex items-center gap-2 transition cursor-pointer ${
                        storyTone === 'whimsical'
                          ? 'bg-[#1E1B4B] text-[#FDFBF7]'
                          : 'bg-[#F5F5F4] text-[#78716C] hover:text-[#1f1b17]'
                      }`}
                    >
                      <Wand2 className={`w-3.5 h-3.5 ${storyTone === 'whimsical' ? 'text-[#F59E0B]' : ''}`} />
                      <span>Whimsical Adventure</span>
                    </button>
                  </div>
                </div>

                <div className="space-y-3">
                  <span className="block text-xs font-bold text-[#1f1b17]">Bedtime Setting Tag</span>
                  <div className="flex flex-wrap gap-2">
                    {THEME_TAGS.map((tag) => {
                      const active = themeTag === tag.id;
                      return (
                        <button
                          key={tag.id}
                          type="button"
                          onClick={() => setThemeTag(tag.id)}
                          className={`min-h-[40px] px-3.5 rounded-full text-xs font-semibold inline-flex items-center gap-1.5 transition cursor-pointer ${
                            active
                              ? 'bg-[#1E1B4B] text-[#FDFBF7]'
                              : 'bg-[#F5F5F4] text-[#78716C] hover:text-[#1f1b17]'
                          }`}
                        >
                          <Trees className={`w-3.5 h-3.5 ${active ? 'text-[#F59E0B]' : ''}`} />
                          <span>{tag.label}</span>
                        </button>
                      );
                    })}
                  </div>
                </div>
              </div>

              {/* Child Name & Narrator Voice */}
              <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
                <label className="block space-y-2">
                  <span className="text-xs font-bold text-[#1f1b17]">Child&apos;s Name</span>
                  <input
                    type="text"
                    value={childName}
                    onChange={(e) => setChildName(e.target.value)}
                    placeholder="e.g. Maya or Leo"
                    className="input-warm w-full py-3.5 px-5 text-sm font-medium text-[#1f1b17]"
                  />
                </label>

                <label className="block space-y-2">
                  <span className="text-xs font-bold text-[#1f1b17]">Narrator Voice</span>
                  <select
                    value={narratorVoice}
                    onChange={(e) => setNarratorVoice(e.target.value)}
                    className="input-warm w-full py-3.5 px-5 text-sm font-medium text-[#1f1b17]"
                  >
                    {NARRATOR_OPTIONS.map((opt) => (
                      <option key={opt.value} value={opt.value}>
                        {opt.label}
                      </option>
                    ))}
                  </select>
                </label>
              </div>

              {/* Actions */}
              <div className="pt-4 border-t border-[#F3E8D6] flex flex-wrap items-center justify-between gap-3">
                <button
                  type="button"
                  onClick={startPhotoAnalysis}
                  className="btn-secondary-outline rounded-full px-5 min-h-[48px] text-sm font-semibold inline-flex items-center gap-2 cursor-pointer"
                >
                  <RefreshCw className="w-4 h-4" />
                  <span>Re-scan</span>
                </button>

                <button
                  type="button"
                  onClick={craftBedtimeStory}
                  className="btn-primary-cushion rounded-full px-7 min-h-[48px] text-sm font-semibold inline-flex items-center gap-2 cursor-pointer"
                >
                  <Sparkles className="w-4 h-4" />
                  <span>Craft Bedtime Story</span>
                </button>
              </div>
            </div>
          </div>
        )}

        {/* ================= STEP 5: WRITING STORY ================= */}
        {activeTab === 'create' && step === 5 && (
          <div className="space-y-6 animate-soft-reveal">
            <div className="elevation-1 rounded-3xl p-6 sm:p-8 space-y-6">
              {writingError ? (
                <div className="py-6 text-center space-y-4 max-w-md mx-auto">
                  <div className="w-14 h-14 rounded-full bg-[#ffdad6] text-[#ba1a1a] mx-auto flex items-center justify-center">
                    <AlertCircle className="w-7 h-7" />
                  </div>
                  <h2 className="font-display text-xl font-semibold text-[#1f1b17]">
                    Could Not Finish Story Synthesis
                  </h2>
                  <p className="text-sm text-[#554336]">{writingError}</p>
                  <div className="flex justify-center gap-3">
                    <button
                      type="button"
                      onClick={() => setStep(4)}
                      className="btn-secondary-outline rounded-full px-5 min-h-[44px] text-sm font-semibold cursor-pointer"
                    >
                      Back to Review
                    </button>
                    <button
                      type="button"
                      onClick={craftBedtimeStory}
                      className="btn-primary-cushion rounded-full px-6 min-h-[44px] text-sm font-semibold cursor-pointer"
                    >
                      Try Again
                    </button>
                  </div>
                </div>
              ) : (
                <>
                  <div className="flex items-center justify-between gap-4">
                    <div>
                      <h2 className="font-display text-2xl font-semibold text-[#1f1b17]">
                        Weaving Your Bedtime Story
                      </h2>
                      <p className="text-sm text-[#554336]">
                        Creating soothing prose and neural voiceover with {narratorVoice}
                      </p>
                    </div>
                    <span className="font-display text-2xl font-bold text-[#D97706] tabular-nums">
                      {writingPercent}%
                    </span>
                  </div>

                  <div className="w-full h-2.5 rounded-full bg-[#f0e6e0] overflow-hidden">
                    <div
                      className="h-full rounded-full bg-gradient-to-r from-[#F59E0B] to-[#D97706] transition-all duration-300"
                      style={{ width: `${writingPercent}%` }}
                    />
                  </div>

                  {/* Creation Milestones Checklist */}
                  <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 bg-[#fcf2eb] border border-[#F3E8D6] rounded-2xl p-5">
                    {[
                      'Combining character descriptions',
                      `Structuring ${selectedPhotos.length || 3}-chapter narrative`,
                      'Composing sleepy rhymes & moral',
                      `Synthesizing cozy ${narratorVoice} voiceover`,
                    ].map((label, idx) => {
                      const stepNum = idx + 1;
                      const done = writingMilestone > stepNum || writingPercent === 100;
                      const active = writingMilestone === stepNum;
                      return (
                        <div key={label} className="flex items-center gap-3 text-sm">
                          <span
                            className={`w-7 h-7 rounded-full flex items-center justify-center text-xs font-bold shrink-0 ${
                              done
                                ? 'bg-[#1E1B4B] text-[#F59E0B]'
                                : active
                                ? 'bg-[#D97706] text-white ring-4 ring-[#D97706]/20'
                                : 'bg-[#eae1da] text-[#78716C]'
                            }`}
                          >
                            {done ? <Check className="w-3.5 h-3.5" /> : stepNum}
                          </span>
                          <span className={done || active ? 'font-semibold text-[#1f1b17]' : 'text-[#78716C]'}>
                            {label}
                          </span>
                        </div>
                      );
                    })}
                  </div>

                  {/* Early Peek Chapter 1 Card */}
                  {earlyPeekChapter && (
                    <div className="rounded-2xl bg-white border border-[#F3E8D6] p-5 space-y-2">
                      <p className="text-xs font-bold text-[#8d4b00]">
                        Early Peek · Chapter 1: {earlyPeekChapter.title}
                      </p>
                      <p className="text-[17px] leading-[27px] text-[#1f1b17] line-clamp-3">
                        {earlyPeekChapter.narrative}
                      </p>
                    </div>
                  )}

                  {/* Parent Bedtime Tip */}
                  <div className="rounded-2xl bg-[#1E1B4B] text-[#FDFBF7] p-5 flex items-center gap-4">
                    <span className="w-10 h-10 rounded-full bg-white/10 text-[#F59E0B] flex items-center justify-center shrink-0">
                      <Moon className="w-5 h-5 fill-current" />
                    </span>
                    <div className="text-sm">
                      <p className="font-semibold text-[#ffdcc3]">Parent Bedtime Tip</p>
                      <p className="text-[#e3dfff]">
                        Dim the room lights and tuck your little one in—the Dream Room player will
                        open automatically once narration is ready.
                      </p>
                    </div>
                  </div>
                </>
              )}
            </div>
          </div>
        )}

        {/* ================= STEP 6: BEDTIME PLAYBACK (DREAM ROOM) ================= */}
        {activeTab === 'bedtime' &&
          (activePlaybackStory ? (
            <DreamRoomPlayer
              story={activePlaybackStory}
              currentChapterIndex={currentChapterIndex}
              isPlaying={isPlaying}
              progressPercent={progressPercent}
              currentTimeSec={audioCurrentSec}
              durationSec={audioDurationSec}
              lullabyEnabled={lullabyEnabled}
              sleepTimerMinutes={sleepTimerMinutes}
              sleepTimerRemainingSec={sleepTimerRemainingSec}
              onTogglePlay={handleTogglePlay}
              onSelectChapter={(idx) => {
                playbackOffsetRef.current = 0;
                playChapterAudio(activePlaybackStory, idx, 0);
              }}
              onSeekDelta={handleSeekDelta}
              onSeekPercent={handleSeekPercent}
              onToggleLullaby={handleToggleLullaby}
              onSelectSleepTimer={handleSelectSleepTimer}
              onToggleFavorite={handleToggleFavorite}
              onNotify={showToast}
            />
          ) : (
            <div className="elevation-1 rounded-3xl p-10 text-center space-y-4 animate-soft-reveal">
              <div className="w-16 h-16 rounded-full bg-[#fcf2eb] border border-[#F3E8D6] mx-auto flex items-center justify-center text-[#D97706]">
                <Moon className="w-7 h-7" />
              </div>
              <div className="space-y-1">
                <h2 className="font-display text-xl font-semibold text-[#1f1b17]">
                  Dream Room Is Quiet
                </h2>
                <p className="text-sm text-[#554336] max-w-sm mx-auto">
                  Select any saved story from your library or weave a new tale from 3 family photos.
                </p>
              </div>
              <button
                type="button"
                onClick={() => {
                  setActiveTab('stories');
                  setStep(1);
                }}
                className="btn-primary-cushion rounded-full px-6 min-h-[48px] text-sm font-semibold cursor-pointer"
              >
                Browse Saved Stories
              </button>
            </div>
          ))}
      </main>

      {/* Persistent Mini Audio Narration Bar when browsing Stories/Create */}
      {activePlaybackStory && activeTab !== 'bedtime' && (
        <div className="fixed bottom-[72px] md:bottom-4 left-4 right-4 z-30 max-w-xl mx-auto">
          <div
            onClick={() => setActiveTab('bedtime')}
            className="rounded-3xl bg-[#1E1B4B] text-[#FDFBF7] px-4 py-3 shadow-[0_8px_24px_rgba(30,27,75,0.22)] border border-[#FEF3C7]/20 flex items-center justify-between gap-3 cursor-pointer"
          >
            <div className="min-w-0 flex-1">
              <p className="text-xs font-bold text-[#ffdcc3] truncate">
                {activePlaybackStory.title}
              </p>
              <p className="text-[11px] text-[#c7c3fe] truncate">
                Chapter {currentChapterIndex + 1} · Tap to open Dream Room
              </p>
            </div>
            <button
              type="button"
              aria-label={isPlaying ? 'Pause' : 'Play'}
              onClick={(e) => {
                e.stopPropagation();
                handleTogglePlay();
              }}
              className="btn-primary-cushion w-11 h-11 rounded-full flex items-center justify-center shrink-0 cursor-pointer"
            >
              {isPlaying ? (
                <Pause className="w-4 h-4 fill-current" />
              ) : (
                <Play className="w-4 h-4 fill-current ml-0.5" />
              )}
            </button>
          </div>
        </div>
      )}

      {/* Mobile Bottom Tab Bar (Thumb Zone) */}
      <nav
        aria-label="Mobile Navigation"
        className="md:hidden fixed bottom-0 left-0 right-0 z-40 bg-[#FDFBF7]/95 backdrop-blur-md border-t border-[#F3E8D6] h-16 px-4 grid grid-cols-3 items-center"
      >
        <button
          type="button"
          onClick={() => {
            setActiveTab('stories');
            setStep(1);
          }}
          className={`min-h-[44px] flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer ${
            activeTab === 'stories' ? 'text-[#D97706]' : 'text-[#78716C]'
          }`}
        >
          <BookOpen className="w-5 h-5" />
          <span className="text-[11px] font-semibold">Stories</span>
        </button>

        <button
          type="button"
          onClick={() => {
            setActiveTab('create');
            if (step < 2 || step === 6) setStep(2);
          }}
          className={`min-h-[44px] flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer ${
            activeTab === 'create' ? 'text-[#D97706]' : 'text-[#78716C]'
          }`}
        >
          <Camera className="w-5 h-5" />
          <span className="text-[11px] font-semibold">Create</span>
        </button>

        <button
          type="button"
          onClick={() => {
            setActiveTab('bedtime');
            if (activePlaybackStory) setStep(6);
          }}
          className={`min-h-[44px] flex flex-col items-center justify-center gap-0.5 transition-colors cursor-pointer ${
            activeTab === 'bedtime' ? 'text-[#D97706]' : 'text-[#78716C]'
          }`}
        >
          <Moon className="w-5 h-5" />
          <span className="text-[11px] font-semibold">Bedtime</span>
        </button>
      </nav>

      {/* In-App Delete Confirmation Modal (Level 3 Overlay) */}
      {storyPendingDelete && (
        <div
          className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#1E1B4B]/45 backdrop-blur-xs p-0 sm:p-4"
          onClick={() => setStoryPendingDelete(null)}
        >
          <div
            className="w-full sm:max-w-sm rounded-t-[32px] sm:rounded-3xl bg-[#FDFBF7] border border-[#F3E8D6] p-6 elevation-3 space-y-4"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="w-10 h-1.5 bg-[#dbc2b0] rounded-full mx-auto sm:hidden" />
            <div className="space-y-1.5">
              <h3 className="font-display text-lg font-semibold text-[#1f1b17]">
                Remove Bedtime Story?
              </h3>
              <p className="text-sm text-[#554336]">
                &ldquo;{storyPendingDelete.title}&rdquo; will be removed from your saved library.
              </p>
            </div>
            <div className="flex gap-3 pt-2">
              <button
                type="button"
                onClick={() => setStoryPendingDelete(null)}
                className="btn-secondary-outline flex-1 min-h-[48px] rounded-full text-sm font-semibold cursor-pointer"
              >
                Keep
              </button>
              <button
                type="button"
                onClick={confirmDeleteStory}
                className="flex-1 min-h-[48px] rounded-full bg-[#ba1a1a] text-white text-sm font-semibold hover:brightness-110 transition cursor-pointer"
              >
                Remove
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Non-intrusive Warm Toast Notification */}
      {toastMessage && (
        <div className="fixed top-20 left-1/2 -translate-x-1/2 z-50 px-5 py-2.5 rounded-full bg-[#1E1B4B] text-[#FDFBF7] text-xs font-semibold shadow-[0_8px_24px_rgba(30,27,75,0.22)] border border-[#FEF3C7]/20">
          {toastMessage}
        </div>
      )}
    </div>
  );
}
