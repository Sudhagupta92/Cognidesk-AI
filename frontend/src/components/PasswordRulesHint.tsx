import { Check, Circle } from 'lucide-react';

export function PasswordRulesHint({ password }: { password: string }) {
  const codePoints = Array.from(password).length;
  const bytes = new TextEncoder().encode(password).length;
  const hasLetter = /\p{L}/u.test(password);
  const hasDigit = /\p{Nd}/u.test(password);

  const rules = [
    { label: '8 to 72 characters (max 72 UTF-8 bytes)', ok: codePoints >= 8 && codePoints <= 72 && bytes <= 72 },
    { label: 'At least one letter', ok: hasLetter },
    { label: 'At least one digit', ok: hasDigit },
  ];

  return (
    <ul className="mt-2 space-y-1 text-xs">
      {rules.map((rule) => (
        <li
          key={rule.label}
          className={`flex items-center gap-1.5 ${rule.ok ? 'text-emerald-700' : 'text-slate-500'}`}
        >
          {rule.ok ? <Check className="h-3.5 w-3.5 text-emerald-600" /> : <Circle className="h-3 w-3 text-slate-400" />}
          <span>{rule.label}</span>
        </li>
      ))}
    </ul>
  );
}
