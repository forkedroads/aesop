import React from 'react';
import { Check } from 'lucide-react';

interface StepRoutingPillProps {
  currentStep: number;
  totalSteps?: number;
  onStepClick?: (step: number) => void;
}

const STEP_LABELS: Record<number, string> = {
  1: 'Home',
  2: 'Pick Photos',
  3: 'Analyzing Photos',
  4: 'Review Details',
  5: 'Writing Story',
  6: 'Bedtime Playback',
};

export const StepRoutingPill: React.FC<StepRoutingPillProps> = ({
  currentStep,
  totalSteps = 6,
  onStepClick,
}) => {
  const steps = Array.from({ length: totalSteps }, (_, i) => i + 1);
  const progressRatio = Math.max(0, Math.min(1, (currentStep - 1) / (totalSteps - 1)));

  return (
    <div className="w-full flex flex-col items-center gap-1.5 px-4 pt-2 pb-1">
      <div
        className="elevation-2 rounded-full px-3.5 py-2 flex items-center gap-2 max-w-md w-full justify-between"
        role="navigation"
        aria-label="Story creation progress"
      >
        <div className="relative flex items-center justify-between flex-1">
          {/* Connecting Track */}
          <div className="absolute left-3.5 right-3.5 top-1/2 -translate-y-1/2 h-[2px] rounded-full bg-[#E7E5E4] overflow-hidden pointer-events-none">
            <div
              className="h-full rounded-full bg-gradient-to-r from-[#F59E0B] to-[#D97706] transition-all duration-300"
              style={{ width: `${progressRatio * 100}%` }}
            />
          </div>

          {steps.map((stepNum) => {
            const isActive = stepNum === currentStep;
            const isCompleted = stepNum < currentStep;
            const canClick = isCompleted && !!onStepClick && stepNum !== 3 && stepNum !== 5;

            return (
              <button
                key={stepNum}
                type="button"
                disabled={!canClick}
                onClick={() => canClick && onStepClick?.(stepNum)}
                title={`Step ${stepNum}: ${STEP_LABELS[stepNum]}`}
                className={`relative z-10 w-7 h-7 rounded-full flex items-center justify-center text-[11px] font-bold tabular-nums transition-all duration-200 ${
                  isActive
                    ? 'bg-[#D97706] text-white ring-4 ring-[#D97706]/20 shadow-sm'
                    : isCompleted
                    ? 'bg-[#1E1B4B] text-[#F59E0B] hover:scale-105 cursor-pointer'
                    : 'bg-[#F5F5F4] text-[#A8A29E] cursor-default'
                }`}
              >
                {isCompleted ? <Check className="w-3.5 h-3.5 stroke-[2.75]" /> : stepNum}
              </button>
            );
          })}
        </div>

        <span className="hidden sm:inline-block pl-2 border-l border-[#F3E8D6] text-xs font-semibold text-[#554336] whitespace-nowrap shrink-0 tabular-nums">
          Step {currentStep} of {totalSteps}
        </span>
      </div>

      <p className="text-[11px] font-semibold text-[#78716C] tracking-wide tabular-nums">
        Step {currentStep} of {totalSteps} <span aria-hidden="true">·</span>{' '}
        <span className="text-[#1f1b17]">{STEP_LABELS[currentStep]}</span>
      </p>
    </div>
  );
};
