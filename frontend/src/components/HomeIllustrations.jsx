export function Arrow() {
  return (
    <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2">
      <path d="M1 12h21m-8-8 8 8-8 8" />
    </svg>
  );
}

export function Pin() {
  return (
    <svg aria-hidden="true" viewBox="0 0 16 20" fill="none" stroke="currentColor" strokeWidth="2">
      <path d="M8 18S2 12 2 8a6 6 0 1 1 12 0c0 4-6 10-6 10Z" />
      <circle cx="8" cy="8" r="2" fill="currentColor" stroke="none" />
    </svg>
  );
}

const steps = [
  {
    label: "Choisis ton sport",
    icon: (
      <g transform="translate(4 1)">
        <path d="M13 29h19M3 37h27m-19 8h12m5 0h14m-1 5h20" strokeWidth="2.5" />
        <path d="M42 35c-1-4 1-8 4-14L56 7q6-6 7 1c0 10 8 10 15 10l3-6 5 1c6 13 11 19 22 23 5 2 6 5 5 11q-1 5-8 5H91C80 52 59 40 42 35Z" />
        <path d="M43 29c15 4 38 17 49 17h21M50 16c6 3 9 9 7 17m25-9 7-4m-3 8 7-4m-2 8 6-4" />
      </g>
    ),
  },
  {
    label: "Trouve une rencontre",
    icon: (
      <>
        <rect x="34" y="11" width="52" height="45" rx="5" />
        <path d="M47 5v11m26-11v11M34 24h52" />
        <path d="M55 32h5v5h-5zm11 0h5v5h-5zm10 0h5v5h-5zM45 43h5v5h-5zm10 0h5v5h-5zm11 0h5v5h-5z" strokeWidth="1" fill="currentColor" />
      </>
    ),
  },
  {
    label: "Rejoins la partie",
    icon: (
      <>
        <circle cx="60" cy="16" r="10" />
        <circle cx="33" cy="22" r="7" />
        <circle cx="87" cy="22" r="7" />
        <path d="M40 53v-3a20 19 0 0 1 40 0v3M17 51v-2a16 15 0 0 1 26-11m34 0a16 15 0 0 1 26 11v2" />
      </>
    ),
  },
];

export function Steps() {
  return (
    <ol className="home-steps">
      {steps.map(({ label, icon }, index) => (
        <li key={label}>
          <span aria-hidden="true">{index + 1}</span>
          <svg aria-hidden="true" viewBox="0 0 120 60" fill="none" stroke="currentColor"
            strokeWidth="3.5" strokeLinejoin="round" strokeLinecap="round">
            {icon}
          </svg>
          {label}
          {index < steps.length - 1 && <Arrow />}
        </li>
      ))}
    </ol>
  );
}
