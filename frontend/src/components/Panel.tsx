import type { ReactNode } from 'react';

type Props = { icon: ReactNode; title: string; tag: string; className?: string; children: ReactNode };

export function Panel({ icon, title, tag, className = '', children }: Props) {
  return (
    <section className={`panel ${className}`}>
      <header className="panel-title">
        {icon}
        <h2>{title}</h2>
        <small>{tag}</small>
      </header>
      {children}
    </section>
  );
}
