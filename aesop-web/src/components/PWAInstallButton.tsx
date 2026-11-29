import React, { useState } from 'react';
import { Download, Share, X } from 'lucide-react';
import { usePWAInstall } from '../hooks/usePWAInstall';

export const PWAInstallButton: React.FC = () => {
  const { isInstallable, isInstalled, isIOS, install } = usePWAInstall();
  const [showIOSGuide, setShowIOSGuide] = useState(false);

  if (isInstalled) return null;

  if (isInstallable) {
    return (
      <button
        type="button"
        onClick={install}
        className="btn-primary-cushion inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer"
      >
        <Download className="w-3.5 h-3.5" />
        <span>Install App</span>
      </button>
    );
  }

  if (isIOS) {
    return (
      <>
        <button
          type="button"
          onClick={() => setShowIOSGuide(true)}
          className="btn-secondary-outline inline-flex items-center gap-1.5 rounded-full px-3.5 min-h-[40px] text-xs font-semibold whitespace-nowrap shrink-0 cursor-pointer"
        >
          <Download className="w-3.5 h-3.5" />
          <span>Install</span>
        </button>

        {showIOSGuide && (
          <div className="fixed inset-0 z-50 flex items-end sm:items-center justify-center bg-[#1E1B4B]/45 backdrop-blur-xs p-0 sm:p-4">
            <div className="w-full sm:max-w-sm rounded-t-[32px] sm:rounded-3xl bg-[#FDFBF7] border border-[#F3E8D6] p-6 elevation-3 space-y-4">
              <div className="w-10 h-1.5 bg-[#dbc2b0] rounded-full mx-auto sm:hidden" />
              <div className="flex items-center justify-between">
                <h3 className="font-display text-lg font-semibold text-[#1f1b17]">Install Aesop</h3>
                <button
                  type="button"
                  onClick={() => setShowIOSGuide(false)}
                  className="w-10 h-10 rounded-full bg-[#f6ece6] flex items-center justify-center text-[#554336]"
                >
                  <X className="w-4 h-4" />
                </button>
              </div>
              <ol className="space-y-3 text-sm text-[#554336]">
                <li className="flex items-start gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-[#1E1B4B] text-white text-xs font-bold flex items-center justify-center shrink-0">1</span>
                  <span>
                    Tap the <strong className="text-[#1f1b17] inline-flex items-center gap-1">Share <Share className="w-3.5 h-3.5 inline" /></strong> button in Safari.
                  </span>
                </li>
                <li className="flex items-start gap-2.5">
                  <span className="w-6 h-6 rounded-full bg-[#D97706] text-white text-xs font-bold flex items-center justify-center shrink-0">2</span>
                  <span>
                    Scroll down and tap <strong className="text-[#1f1b17]">Add to Home Screen</strong>.
                  </span>
                </li>
              </ol>
              <button
                type="button"
                onClick={() => setShowIOSGuide(false)}
                className="btn-primary-cushion w-full min-h-[48px] rounded-full text-sm font-semibold"
              >
                Got it
              </button>
            </div>
          </div>
        )}
      </>
    );
  }

  return null;
};
