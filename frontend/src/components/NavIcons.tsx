import type { SVGProps } from 'react'

type IconProps = SVGProps<SVGSVGElement>

const base: IconProps = {
  width: 20,
  height: 20,
  viewBox: '0 0 24 24',
  fill: 'none',
  stroke: 'currentColor',
  strokeWidth: 1.85,
  strokeLinecap: 'round',
  strokeLinejoin: 'round',
  'aria-hidden': true,
}

export function HomeIcon(props: IconProps) {
  return (
    <svg {...base} {...props}>
      <path d="M3.5 10.8 12 4l8.5 6.8" />
      <path d="M5.5 9.5V19a1.5 1.5 0 0 0 1.5 1.5h10a1.5 1.5 0 0 0 1.5-1.5V9.5" />
      <path d="M10 20.5v-5.5a2 2 0 0 1 4 0v5.5" />
    </svg>
  )
}

export function ShelfIcon(props: IconProps) {
  return (
    <svg {...base} {...props}>
      <rect x="4" y="4.5" width="4" height="15" rx="1" />
      <rect x="10" y="6.5" width="4" height="13" rx="1" />
      <path d="m16.2 5.4 3.7 13.3a1 1 0 0 1-.7 1.2l-1.9.5a1 1 0 0 1-1.2-.7L12.4 6.4" />
      <path d="M3 20h18" />
    </svg>
  )
}

export function PlusIcon(props: IconProps) {
  return (
    <svg {...base} strokeWidth={2.2} {...props}>
      <path d="M12 5v14M5 12h14" />
    </svg>
  )
}

export function MembersIcon(props: IconProps) {
  return (
    <svg {...base} {...props}>
      <circle cx="9.2" cy="8.5" r="3.2" />
      <path d="M3.5 19.5a5.7 5.7 0 0 1 11.4 0" />
      <circle cx="16.5" cy="9.5" r="2.4" />
      <path d="M16.5 14.3a4.3 4.3 0 0 1 4 4.7" />
    </svg>
  )
}

export function ChatIcon(props: IconProps) {
  return (
    <svg {...base} {...props}>
      <path d="M5.5 17.5 3.5 20.5l4.4-1a8.5 8.5 0 1 0-2.4-2Z" />
      <path d="M8.8 11.2h6.4M8.8 14.2h4" />
    </svg>
  )
}

export function OpenBookIcon(props: IconProps) {
  return (
    <svg {...base} width={18} height={18} {...props}>
      <path d="M12 6.5c-2-1.5-5-1.8-7.5-1v11.5c2.5-.8 5.5-.5 7.5 1" />
      <path d="M12 6.5c2-1.5 5-1.8 7.5-1v11.5c-2.5-.8-5.5-.5-7.5 1" />
      <path d="M12 6.5V18" />
    </svg>
  )
}

export function BookmarkIcon(props: IconProps) {
  return (
    <svg {...base} width={14} height={14} {...props}>
      <path d="M6.5 4h11a1 1 0 0 1 1 1v15.5l-6.5-4-6.5 4V5a1 1 0 0 1 1-1Z" />
    </svg>
  )
}

export function SettingsIcon(props: IconProps) {
  return (
    <svg {...base} width={18} height={18} {...props}>
      <circle cx="12" cy="12" r="3" />
      <path d="M19.4 15a1.65 1.65 0 0 0 .33 1.82l.06.06a2 2 0 1 1-2.83 2.83l-.06-.06a1.65 1.65 0 0 0-1.82-.33 1.65 1.65 0 0 0-1 1.51V21a2 2 0 1 1-4 0v-.09a1.65 1.65 0 0 0-1-1.51 1.65 1.65 0 0 0-1.82.33l-.06.06a2 2 0 1 1-2.83-2.83l.06-.06a1.65 1.65 0 0 0 .33-1.82 1.65 1.65 0 0 0-1.51-1H3a2 2 0 1 1 0-4h.09a1.65 1.65 0 0 0 1.51-1 1.65 1.65 0 0 0-.33-1.82l-.06-.06a2 2 0 1 1 2.83-2.83l.06.06a1.65 1.65 0 0 0 1.82.33h.08a1.65 1.65 0 0 0 1-1.51V3a2 2 0 1 1 4 0v.09a1.65 1.65 0 0 0 1 1.51 1.65 1.65 0 0 0 1.82-.33l.06-.06a2 2 0 1 1 2.83 2.83l-.06.06a1.65 1.65 0 0 0-.33 1.82v.08a1.65 1.65 0 0 0 1.51 1H21a2 2 0 1 1 0 4h-.09a1.65 1.65 0 0 0-1.51 1Z" />
    </svg>
  )
}

export function BackIcon(props: IconProps) {
  return (
    <svg {...base} width={20} height={20} strokeWidth={2.1} {...props}>
      <path d="M15 5.5 8.5 12 15 18.5" />
    </svg>
  )
}

export function CardsIcon(props: IconProps) {
  return (
    <svg {...base} width={18} height={18} {...props}>
      <rect x="7" y="4" width="12" height="16" rx="2" />
      <path d="M5 7.5 4.2 7.8A2 2 0 0 0 3 10.3l2.6 8.3a2 2 0 0 0 2.5 1.3L10 19.3" />
      <path d="M13 9.5 14 12l2 .2-1.5 1.4.4 2-1.9-1-1.9 1 .4-2L10 12.2l2-.2 1-2.5Z" />
    </svg>
  )
}

export function UnlockIcon(props: IconProps) {
  return (
    <svg {...base} width={14} height={14} {...props}>
      <rect x="5" y="11" width="14" height="9.5" rx="2" />
      <path d="M8.5 11V7.5a3.5 3.5 0 0 1 6.7-1.4" />
    </svg>
  )
}
