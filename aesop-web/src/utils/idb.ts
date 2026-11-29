import { openDB, DBSchema, IDBPDatabase } from 'idb';

interface PhotoStoryDB extends DBSchema {
  audioCache: {
    key: string; // storyId_chapterIndex
    value: ArrayBuffer;
  };
  photoCache: {
    key: string; // photoURI
    value: string; // base64 or blob URL
  };
}

let dbPromise: Promise<IDBPDatabase<PhotoStoryDB>> | null = null;

function getDB() {
  if (!dbPromise) {
    dbPromise = openDB<PhotoStoryDB>('photo-story-db', 1, {
      upgrade(db) {
        if (!db.objectStoreNames.contains('audioCache')) {
          db.createObjectStore('audioCache');
        }
        if (!db.objectStoreNames.contains('photoCache')) {
          db.createObjectStore('photoCache');
        }
      },
    });
  }
  return dbPromise;
}

export async function cacheAudioBuffer(storyId: string, chapterIndex: number, buffer: ArrayBuffer) {
  try {
    const db = await getDB();
    await db.put('audioCache', buffer, `${storyId}_${chapterIndex}`);
  } catch (e) {
    console.error('Error caching audio buffer:', e);
  }
}

export async function getCachedAudioBuffer(storyId: string, chapterIndex: number): Promise<ArrayBuffer | undefined> {
  try {
    const db = await getDB();
    return await db.get('audioCache', `${storyId}_${chapterIndex}`);
  } catch (e) {
    console.error('Error getting cached audio buffer:', e);
    return undefined;
  }
}
