interface StepProgressProps {
  total: number;
  current: number;
  labels?: string[];
  className?: string;
}

/**
 * Luminous step progress indicator (pill bars or labeled timeline) from Nocturne / Atelier.
 */
export function StepProgress({
  total,
  current,
  labels,
  className = "",
}: StepProgressProps) {
  if (labels && labels.length === total) {
    return (
      <ol
        className={`grid gap-2 text-[11px] text-center ${className}`}
        style={{ gridTemplateColumns: `repeat(${total}, minmax(0, 1fr))` }}
        aria-label="Progress"
      >
        {labels.map((label, idx) => {
          const stepNumber = idx + 1;
          const active = stepNumber <= current;
          return (
            <li
              key={label}
              className={`border-t-2 pt-2 transition-colors duration-300 ${
                active ? "border-accent text-ink" : "rule opacity-55"
              }`}
              aria-current={stepNumber === current ? "step" : undefined}
            >
              {label}
            </li>
          );
        })}
      </ol>
    );
  }

  return (
    <div className={`flex justify-center gap-2 ${className}`} aria-label="Progress">
      {Array.from({ length: total }, (_, idx) => {
        const active = idx + 1 <= current;
        return (
          <span
            key={idx}
            className={`h-1 w-12 rounded-full transition-all duration-300 ${
              active
                ? "bg-accent shadow-[0_0_10px_rgb(var(--accent))]"
                : "bg-ink/15"
            }`}
          />
        );
      })}
    </div>
  );
}
