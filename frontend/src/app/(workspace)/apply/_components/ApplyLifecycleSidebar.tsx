import type { ApplicationStatus } from "@/types/api";

interface ApplyLifecycleSidebarProps {
  hasApplication: boolean;
  status?: ApplicationStatus;
}

export function ApplyLifecycleSidebar({
  hasApplication,
  status,
}: ApplyLifecycleSidebarProps) {
  const steps = [
    {
      title: "Submitted",
      detail: "Your application is recorded in Pending status",
      done: hasApplication,
    },
    {
      title: "In review",
      detail: "An administrator or curator reviews your portfolio",
      done: status === "APPROVED" || status === "REJECTED",
    },
    {
      title: "Decision",
      detail: "Approved, or returned with feedback so you can resubmit",
      done: status === "APPROVED",
    },
    {
      title: "Publish",
      detail: "Authorized artists can list artworks, run auctions & accept commissions",
      done: status === "APPROVED",
    },
  ];

  return (
    <div className="lg:col-span-5">
      <div className="lg:sticky lg:top-[110px]">
        <p className="label text-accent">Artist application</p>
        <h1 className="font-display text-5xl md:text-7xl tracking-tight mt-3">
          Show us your <em className="italic">world</em>.
        </h1>
        <p className="mt-5 opacity-70 text-lg leading-relaxed">
          Approved artists can publish work, sell, take commissions and join exhibitions.
          Submitting an application does not grant publishing privileges until approved.
        </p>

        <ol className="mt-10 space-y-5">
          {steps.map((step, index) => (
            <li key={step.title} className="flex gap-4">
              <span
                className={`w-9 h-9 rounded-full grid place-items-center text-sm shrink-0 ${
                  step.done ? "bg-accent text-paper font-semibold" : "border rule"
                }`}
              >
                {step.done ? "✓" : index + 1}
              </span>
              <span>
                <span className="block font-semibold">{step.title}</span>
                <span className="text-sm opacity-60">{step.detail}</span>
              </span>
            </li>
          ))}
        </ol>
      </div>
    </div>
  );
}
