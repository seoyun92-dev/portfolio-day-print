// 아직 만들지 않은 메뉴 (사이드바 링크만 있음)
export default function Soon({ name }: { name: string }) {
  return (
    <div className="soonpage">
      <b>{name}</b>
      <p>PC 화면은 아직 준비 중이에요. 폰 앱에서 이용해 주세요.</p>
    </div>
  );
}
