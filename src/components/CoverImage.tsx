import { useState } from 'react';
import { Disc3 } from 'lucide-react';

interface CoverImageProps {
  src?: string;
  alt: string;
  className?: string;
}

export function CoverImage({ src, alt, className = 'w-10 h-10 rounded-md' }: CoverImageProps) {
  const [failed, setFailed] = useState(false);

  if (!src || failed) {
    return (
      <div
        className={`${className} flex items-center justify-center bg-gradient-to-br from-[#1F2430] to-[#111318] border border-white/10 text-zinc-500 shrink-0`}
        aria-label={alt}
      >
        <Disc3 className="w-1/2 h-1/2 opacity-70" />
      </div>
    );
  }

  return (
    <img
      src={src}
      alt={alt}
      referrerPolicy="no-referrer"
      onError={() => setFailed(true)}
      className={`${className} object-cover shrink-0 border border-white/10 bg-[#141720]`}
    />
  );
}
